#include "usb_profiles.h"

#include <Arduino.h>
#include <string.h>

#include "USB.h"
#include "esp32-hal-tinyusb.h"
#include "tusb.h"
#include "device/usbd.h"
#include "device/usbd_pvt.h"
#include "class/hid/hid_device.h"

namespace hidbridge {

UsbProfiles gUsbProfiles;

namespace {

constexpr uint8_t kMsOsVendorCode = 0x20;
constexpr uint16_t kXboxVid = 0x045E;
// Composite-safe Xbox 360 PID paired with MS OS 1.0 "XUSB10" so Windows binds xusb22.sys
// on MI_01 while keeping Keyboard/Mouse HID on MI_00, and Linux/Android xpad binds via VID 0x045E.
constexpr uint16_t kXboxPid = 0x02A9;
constexpr uint16_t kDs4Vid = 0x054C;
constexpr uint16_t kDs4Pid = 0x09CC;

// Gamepad bits matching HidKeyCodes.kt & TinyUSB hid_gamepad_button_bm_t
constexpr uint32_t kGpA = (1u << 0);
constexpr uint32_t kGpB = (1u << 1);
constexpr uint32_t kGpX = (1u << 3);
constexpr uint32_t kGpY = (1u << 4);
constexpr uint32_t kGpL1 = (1u << 6);
constexpr uint32_t kGpR1 = (1u << 7);
constexpr uint32_t kGpL2 = (1u << 8);
constexpr uint32_t kGpR2 = (1u << 9);
constexpr uint32_t kGpSelect = (1u << 10);
constexpr uint32_t kGpStart = (1u << 11);
constexpr uint32_t kGpMode = (1u << 12);
constexpr uint32_t kGpL3 = (1u << 13);
constexpr uint32_t kGpR3 = (1u << 14);

UsbControllerProfile gActiveProfile = USB_PROFILE_GENERIC;
uint8_t gCustomItfNum = 0xFF;
uint8_t gEpIn = 0;
uint8_t gEpOut = 0;
uint8_t gDs4PacketCounter = 0;

uint8_t gDs4HidDescriptor[9] = {};

static uint8_t gTxBuf[64] __attribute__((aligned(4)));
static uint8_t gRxBuf[64] __attribute__((aligned(4)));
static uint8_t gCtrlBuf[64] __attribute__((aligned(4)));

static const char* gManufacturerStr = "Espressif Systems";
static const char* gProductStr = "S3 HID Bridge";
static char gSerialStr[20] = "00:00:00:00:00:00";

static const uint8_t kDs4ReportDesc[] = {
    0x05, 0x01,        // Usage Page (Generic Desktop)
    0x09, 0x05,        // Usage (Game Pad)
    0xA1, 0x01,        // Collection (Application)
    0x85, 0x01,        //   Report ID (1)
    0x09, 0x30,        //   Usage (X)
    0x09, 0x31,        //   Usage (Y)
    0x09, 0x32,        //   Usage (Z) -> Right Stick X
    0x09, 0x35,        //   Usage (Rz) -> Right Stick Y
    0x15, 0x00,        //   Logical Minimum (0)
    0x26, 0xFF, 0x00,  //   Logical Maximum (255)
    0x75, 0x08,        //   Report Size (8)
    0x95, 0x04,        //   Report Count (4)
    0x81, 0x02,        //   Input (Data,Var,Abs)
    0x09, 0x39,        //   Usage (Hat switch)
    0x15, 0x00,        //   Logical Minimum (0)
    0x25, 0x07,        //   Logical Maximum (7)
    0x35, 0x00,        //   Physical Minimum (0)
    0x46, 0x3B, 0x01,  //   Physical Maximum (315)
    0x65, 0x14,        //   Unit (Eng Rot:Angular Pos)
    0x75, 0x04,        //   Report Size (4)
    0x95, 0x01,        //   Report Count (1)
    0x81, 0x42,        //   Input (Data,Var,Abs,Null)
    0x35, 0x00,        //   Physical Minimum (0)
    0x45, 0x00,        //   Physical Maximum (0)
    0x65, 0x00,        //   Unit (None)
    0x05, 0x09,        //   Usage Page (Button)
    0x19, 0x01,        //   Usage Minimum (0x01)
    0x29, 0x0E,        //   Usage Maximum (0x0E)
    0x15, 0x00,        //   Logical Minimum (0)
    0x25, 0x01,        //   Logical Maximum (1)
    0x75, 0x01,        //   Report Size (1)
    0x95, 0x0E,        //   Report Count (14)
    0x81, 0x02,        //   Input (Data,Var,Abs)
    0x06, 0x00, 0xFF,  //   Usage Page (Vendor Defined 0xFF00)
    0x09, 0x20,        //   Usage (0x20) -> 6-bit packet counter
    0x75, 0x06,        //   Report Size (6)
    0x95, 0x01,        //   Report Count (1)
    0x15, 0x00,        //   Logical Minimum (0)
    0x25, 0x3F,        //   Logical Maximum (63)
    0x81, 0x02,        //   Input (Data,Var,Abs)
    0x05, 0x01,        //   Usage Page (Generic Desktop)
    0x09, 0x33,        //   Usage (Rx) -> L2 Trigger
    0x09, 0x34,        //   Usage (Ry) -> R2 Trigger
    0x15, 0x00,        //   Logical Minimum (0)
    0x26, 0xFF, 0x00,  //   Logical Maximum (255)
    0x75, 0x08,        //   Report Size (8)
    0x95, 0x02,        //   Report Count (2)
    0x81, 0x02,        //   Input (Data,Var,Abs)
    0x06, 0x00, 0xFF,  //   Usage Page (Vendor Defined 0xFF00)
    0x09, 0x21,        //   Usage (0x21) -> IMU + Touchpad payload (54B)
    0x95, 0x36,        //   Report Count (54)
    0x81, 0x02,        //   Input (Data,Var,Abs)
    0x85, 0x05,        //   Report ID (5)
    0x09, 0x22,        //   Usage (0x22) -> USB Output (rumble/lightbar)
    0x95, 0x1F,        //   Report Count (31)
    0x91, 0x02,        //   Output (Data,Var,Abs)
    0x85, 0x02,        //   Report ID (2) -> Calibration feature (37B)
    0x09, 0x23,        //   Usage (0x23)
    0x95, 0x24,        //   Report Count (36)
    0xB1, 0x02,        //   Feature (Data,Var,Abs)
    0x85, 0x12,        //   Report ID (18) -> Pairing MAC feature (16B)
    0x09, 0x24,        //   Usage (0x24)
    0x95, 0x0F,        //   Report Count (15)
    0xB1, 0x02,        //   Feature (Data,Var,Abs)
    0x85, 0xA3,        //   Report ID (163) -> Firmware version feature (49B)
    0x09, 0x25,        //   Usage (0x25)
    0x95, 0x30,        //   Report Count (48)
    0xB1, 0x02,        //   Feature (Data,Var,Abs)
    0x85, 0x04,        //   Report ID (4)
    0x09, 0x26,        //   Usage (0x26)
    0x95, 0x13,        //   Report Count (19)
    0xB1, 0x02,        //   Feature (Data,Var,Abs)
    0xC0,              // End Collection
};

constexpr uint16_t kXboxDescLen = 9 + 16 + 7 + 7;  // Interface + XInput 0x21 + EP IN + EP OUT
constexpr uint16_t kDs4DescLen = 9 + 9 + 7 + 7;    // Interface + HID 0x21 + EP OUT + EP IN

uint16_t loadXboxInterfaceDescriptor(uint8_t* dst, uint8_t* itf) {
  uint8_t epIn = tinyusb_get_free_in_endpoint();
  uint8_t epOut = tinyusb_get_free_out_endpoint();
  if (epIn == 0 || epOut == 0) {
    return 0;
  }

  gCustomItfNum = *itf;
  *itf += 1;
  uint8_t epInAddr = static_cast<uint8_t>(0x80u | epIn);

  const uint8_t desc[kXboxDescLen] = {
      // Interface Descriptor: Vendor-Specific XInput (0xFF / 0x5D / 0x01)
      9, TUSB_DESC_INTERFACE, gCustomItfNum, 0, 2, 0xFF, 0x5D, 0x01, 0x00,
      // XInput Functional Descriptor (0x21)
      0x10, 0x21, 0x10, 0x01, 0x01, 0x24, epInAddr, 0x14, 0x03, 0x00, 0x03, 0x13, epOut, 0x00, 0x03, 0x00,
      // Interrupt IN Endpoint (32B, 4ms)
      7, TUSB_DESC_ENDPOINT, epInAddr, TUSB_XFER_INTERRUPT, 0x20, 0x00, 0x04,
      // Interrupt OUT Endpoint (32B, 8ms)
      7, TUSB_DESC_ENDPOINT, epOut, TUSB_XFER_INTERRUPT, 0x20, 0x00, 0x08,
  };
  memcpy(dst, desc, kXboxDescLen);
  return kXboxDescLen;
}

uint16_t loadDs4InterfaceDescriptor(uint8_t* dst, uint8_t* itf) {
  uint8_t epIn = tinyusb_get_free_in_endpoint();
  uint8_t epOut = tinyusb_get_free_out_endpoint();
  if (epIn == 0 || epOut == 0) {
    return 0;
  }

  gCustomItfNum = *itf;
  *itf += 1;
  uint8_t epInAddr = static_cast<uint8_t>(0x80u | epIn);
  const uint16_t reportLen = sizeof(kDs4ReportDesc);

  const uint8_t hidDesc[9] = {
      9, HID_DESC_TYPE_HID, U16_TO_U8S_LE(0x0111), 0, 1, HID_DESC_TYPE_REPORT,
      U16_TO_U8S_LE(reportLen),
  };
  memcpy(gDs4HidDescriptor, hidDesc, sizeof(hidDesc));

  const uint8_t desc[kDs4DescLen] = {
      // Interface Descriptor: HID Class, no boot protocol
      9, TUSB_DESC_INTERFACE, gCustomItfNum, 0, 2, TUSB_CLASS_HID, 0x00, 0x00, 0x05,
      // HID Descriptor
      9, HID_DESC_TYPE_HID, U16_TO_U8S_LE(0x0111), 0, 1, HID_DESC_TYPE_REPORT,
      U16_TO_U8S_LE(reportLen),
      // Endpoint OUT (64B, 5ms)
      7, TUSB_DESC_ENDPOINT, epOut, TUSB_XFER_INTERRUPT, U16_TO_U8S_LE(64), 0x05,
      // Endpoint IN (64B, 5ms)
      7, TUSB_DESC_ENDPOINT, epInAddr, TUSB_XFER_INTERRUPT, U16_TO_U8S_LE(64), 0x05,
  };
  memcpy(dst, desc, kDs4DescLen);
  return kDs4DescLen;
}

void buildNeutralDs4Report(uint8_t* out64) {
  memset(out64, 0, 64);
  out64[0] = 0x01;
  out64[1] = 0x80;  // LX center
  out64[2] = 0x80;  // LY center
  out64[3] = 0x80;  // RX center
  out64[4] = 0x80;  // RY center
  out64[5] = 0x08;  // Hat center (neutral)
  out64[6] = 0x00;
  out64[7] = (gDs4PacketCounter++ & 0x3Fu) << 2;
  out64[12] = 0x1B;
  out64[21] = 0x00;
  out64[22] = 0x20;  // Accel Z ~ +1g
  out64[30] = 0x1F;  // USB cable + full battery
  out64[35] = 0x80;  // Touch 0 inactive
  out64[39] = 0x80;  // Touch 1 inactive
  out64[44] = 0x80;
  out64[48] = 0x80;
}

void customDriverInit() {
  gEpIn = 0;
  gEpOut = 0;
  buildNeutralDs4Report(gTxBuf);
}

bool customDriverDeinit() {
  gEpIn = 0;
  gEpOut = 0;
  return true;
}

void customDriverReset(uint8_t rhport) {
  (void)rhport;
  gEpIn = 0;
  gEpOut = 0;
}

uint16_t customDriverOpen(uint8_t rhport, tusb_desc_interface_t const* descIntf, uint16_t maxLen) {
  if (!descIntf) return 0;

  if (gActiveProfile == USB_PROFILE_XBOX360 &&
      descIntf->bInterfaceClass == 0xFF &&
      descIntf->bInterfaceSubClass == 0x5D &&
      descIntf->bInterfaceProtocol == 0x01) {
    if (maxLen < kXboxDescLen) return 0;
    const uint8_t* p = reinterpret_cast<const uint8_t*>(descIntf);
    p += descIntf->bLength;  // skip Interface (9)
    if (p[1] != 0x21) return 0;
    p += p[0];               // skip XInput 0x21 descriptor (16)

    for (uint8_t i = 0; i < 2; ++i) {
      auto const* ep = reinterpret_cast<tusb_desc_endpoint_t const*>(p);
      if (ep->bDescriptorType != TUSB_DESC_ENDPOINT) return 0;
      if (!usbd_edpt_open(rhport, ep)) return 0;
      if (tu_edpt_dir(ep->bEndpointAddress) == TUSB_DIR_IN) {
        gEpIn = ep->bEndpointAddress;
      } else {
        gEpOut = ep->bEndpointAddress;
      }
      p += ep->bLength;
    }
    if (gEpOut != 0 && !usbd_edpt_busy(rhport, gEpOut)) {
      usbd_edpt_xfer(rhport, gEpOut, gRxBuf, 32, false);
    }
    return kXboxDescLen;
  }

  if (gActiveProfile == USB_PROFILE_DUALSHOCK4 &&
      descIntf->bInterfaceNumber == gCustomItfNum &&
      descIntf->bInterfaceClass == TUSB_CLASS_HID) {
    if (maxLen < kDs4DescLen) return 0;
    const uint8_t* p = reinterpret_cast<const uint8_t*>(descIntf);
    p += descIntf->bLength;  // Interface (9)
    if (p[1] != HID_DESC_TYPE_HID) return 0;
    p += p[0];               // HID Descriptor (9)

    for (uint8_t i = 0; i < 2; ++i) {
      auto const* ep = reinterpret_cast<tusb_desc_endpoint_t const*>(p);
      if (ep->bDescriptorType != TUSB_DESC_ENDPOINT) return 0;
      if (!usbd_edpt_open(rhport, ep)) return 0;
      if (tu_edpt_dir(ep->bEndpointAddress) == TUSB_DIR_IN) {
        gEpIn = ep->bEndpointAddress;
      } else {
        gEpOut = ep->bEndpointAddress;
      }
      p += ep->bLength;
    }
    if (gEpOut != 0 && !usbd_edpt_busy(rhport, gEpOut)) {
      usbd_edpt_xfer(rhport, gEpOut, gRxBuf, 64, false);
    }
    return kDs4DescLen;
  }

  return 0;
}

bool customDriverControlXferCb(uint8_t rhport, uint8_t stage, tusb_control_request_t const* request) {
  if (gActiveProfile != USB_PROFILE_DUALSHOCK4) {
    return false;
  }
  if (request->wIndex != gCustomItfNum) {
    return false;
  }

  if (request->bmRequestType_bit.type == TUSB_REQ_TYPE_STANDARD &&
      request->bRequest == TUSB_REQ_GET_DESCRIPTOR) {
    if (stage != CONTROL_STAGE_SETUP) return true;
    uint8_t descType = static_cast<uint8_t>(request->wValue >> 8);
    if (descType == HID_DESC_TYPE_HID) {
      uint16_t len = min<uint16_t>(request->wLength, sizeof(gDs4HidDescriptor));
      return tud_control_xfer(rhport, request, gDs4HidDescriptor, len);
    }
    if (descType == HID_DESC_TYPE_REPORT) {
      uint16_t len = min<uint16_t>(request->wLength, sizeof(kDs4ReportDesc));
      return tud_control_xfer(rhport, request, const_cast<uint8_t*>(kDs4ReportDesc), len);
    }
    return false;
  }

  if (request->bmRequestType_bit.type == TUSB_REQ_TYPE_CLASS) {
    if (stage != CONTROL_STAGE_SETUP) return true;
    uint8_t reportType = static_cast<uint8_t>(request->wValue >> 8);
    uint8_t reportId = static_cast<uint8_t>(request->wValue & 0xFF);

    switch (request->bRequest) {
      case HID_REQ_CONTROL_GET_REPORT: {
        memset(gCtrlBuf, 0, sizeof(gCtrlBuf));
        gCtrlBuf[0] = reportId;
        uint16_t respLen = min<uint16_t>(request->wLength, sizeof(gCtrlBuf));

        if (reportType == HID_REPORT_TYPE_FEATURE && reportId == 0x02) {
          // Neutral IMU calibration (unity gyro/accel scaling)
          static const uint8_t kCalib[37] = {
              0x02, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
              0x00, 0x22, 0x00, 0xDD, 0x00, 0x22, 0x00, 0xDD,
              0x00, 0x22, 0x00, 0xDD, 0x1C, 0x02, 0x1C, 0x02,
              0x00, 0x20, 0x00, 0xE0, 0x00, 0x20, 0x00, 0xE0,
              0x00, 0x20, 0x00, 0xE0, 0x00, 0x00,
          };
          respLen = min<uint16_t>(request->wLength, sizeof(kCalib));
          memcpy(gCtrlBuf, kCalib, respLen);
        } else if (reportType == HID_REPORT_TYPE_FEATURE && reportId == 0x12) {
          uint64_t mac = ESP.getEfuseMac();
          for (int i = 0; i < 6; ++i) {
            gCtrlBuf[1 + i] = static_cast<uint8_t>((mac >> (i * 8)) & 0xFF);
          }
          gCtrlBuf[7] = 0x08;
          gCtrlBuf[8] = 0x25;
          respLen = min<uint16_t>(request->wLength, 16);
        } else if (reportType == HID_REPORT_TYPE_FEATURE && reportId == 0xA3) {
          static const char kDate[] = "Aug  3 2013";
          static const char kTime[] = "07:01:12";
          memcpy(gCtrlBuf + 1, kDate, sizeof(kDate) - 1);
          memcpy(gCtrlBuf + 17, kTime, sizeof(kTime) - 1);
          gCtrlBuf[33] = 0x01;
          gCtrlBuf[35] = 0x00;
          gCtrlBuf[36] = 0x01;
          gCtrlBuf[40] = 0x00;
          gCtrlBuf[41] = 0x18;
          gCtrlBuf[42] = 0x01;
          respLen = min<uint16_t>(request->wLength, 49);
        } else if (reportType == HID_REPORT_TYPE_INPUT && reportId == 0x01) {
          respLen = min<uint16_t>(request->wLength, 64);
          memcpy(gCtrlBuf, gTxBuf, respLen);
        }
        return tud_control_xfer(rhport, request, gCtrlBuf, respLen);
      }

      case HID_REQ_CONTROL_SET_REPORT: {
        if (request->wLength > 0) {
          uint16_t rxLen = min<uint16_t>(request->wLength, sizeof(gCtrlBuf));
          return tud_control_xfer(rhport, request, gCtrlBuf, rxLen);
        }
        return tud_control_status(rhport, request);
      }

      case HID_REQ_CONTROL_GET_IDLE:
        gCtrlBuf[0] = 0;
        return tud_control_xfer(rhport, request, gCtrlBuf, 1);

      case HID_REQ_CONTROL_GET_PROTOCOL:
        gCtrlBuf[0] = HID_PROTOCOL_REPORT;
        return tud_control_xfer(rhport, request, gCtrlBuf, 1);

      case HID_REQ_CONTROL_SET_IDLE:
      case HID_REQ_CONTROL_SET_PROTOCOL:
        return tud_control_status(rhport, request);

      default:
        return false;
    }
  }

  return false;
}

bool customDriverXferCb(uint8_t rhport, uint8_t epAddr, xfer_result_t result, uint32_t xferredBytes) {
  (void)result;
  (void)xferredBytes;
  if (epAddr != 0 && epAddr == gEpOut) {
    uint16_t len = (gActiveProfile == USB_PROFILE_XBOX360) ? 32 : 64;
    usbd_edpt_xfer(rhport, gEpOut, gRxBuf, len, false);
  }
  return true;
}

const usbd_class_driver_t kGamepadAppDrivers[] = {
    {
        .name = "GAMEPAD_PROFILE",
        .init = customDriverInit,
        .deinit = customDriverDeinit,
        .reset = customDriverReset,
        .open = customDriverOpen,
        .control_xfer_cb = customDriverControlXferCb,
        .xfer_cb = customDriverXferCb,
        .xfer_isr = nullptr,
        .sof = nullptr,
    },
};

inline int16_t axis8ToXbox16(int8_t v, bool invert) {
  int32_t scaled = (v == 127) ? 32767 : ((v == -127) ? -32767 : static_cast<int32_t>(v) * 258);
  if (invert) scaled = -scaled;
  if (scaled > 32767) scaled = 32767;
  if (scaled < -32768) scaled = -32768;
  return static_cast<int16_t>(scaled);
}

inline uint8_t axis8ToDs4U8(int8_t v) {
  int32_t val = 128 + static_cast<int32_t>(v);
  if (val < 0) val = 0;
  if (val > 255) val = 255;
  return static_cast<uint8_t>(val);
}

inline uint8_t trigger8ToU8(int8_t v) {
  int32_t val = 128 + static_cast<int32_t>(v);
  if (val < 0) val = 0;
  if (val > 255) val = 255;
  return static_cast<uint8_t>(val);
}

void initSerialString() {
  uint64_t mac = ESP.getEfuseMac();
  uint8_t b[6];
  memcpy(b, &mac, 6);
  snprintf(
      gSerialStr,
      sizeof(gSerialStr),
      "%02X:%02X:%02X:%02X:%02X:%02X",
      b[0], b[1], b[2], b[3], b[4], b[5]
  );
}

}  // namespace

void UsbProfiles::configure(UsbControllerProfile profile) {
  _profile = profile;
  gActiveProfile = profile;
  initSerialString();

  if (profile == USB_PROFILE_XBOX360) {
    gManufacturerStr = "Microsoft";
    gProductStr = "Xbox 360 Controller + Bridge";
    USB.VID(kXboxVid);
    USB.PID(kXboxPid);
    USB.usbClass(0x00);
    USB.usbSubClass(0x00);
    USB.usbProtocol(0x00);
    USB.firmwareVersion(0x0114);
    USB.manufacturerName(gManufacturerStr);
    USB.productName(gProductStr);
    USB.usbPower(150);
    tinyusb_enable_interface(USB_INTERFACE_CUSTOM, kXboxDescLen, loadXboxInterfaceDescriptor);
  } else if (profile == USB_PROFILE_DUALSHOCK4) {
    gManufacturerStr = "Sony Interactive Entertainment";
    gProductStr = "Wireless Controller";
    USB.VID(kDs4Vid);
    USB.PID(kDs4Pid);
    USB.usbClass(0x00);
    USB.usbSubClass(0x00);
    USB.usbProtocol(0x00);
    USB.firmwareVersion(0x0100);
    USB.manufacturerName(gManufacturerStr);
    USB.productName(gProductStr);
    USB.usbPower(150);
    tinyusb_enable_interface(USB_INTERFACE_CUSTOM, kDs4DescLen, loadDs4InterfaceDescriptor);
  } else {
    gManufacturerStr = "Espressif Systems";
    gProductStr = "S3 HID Bridge";
    USB.VID(0x303A);
    USB.PID(0x1001);
    USB.manufacturerName(gManufacturerStr);
    USB.productName(gProductStr);
    USB.usbPower(150);
  }
}

void UsbProfiles::sendGamepadState(const GamepadStatePacket& pkt) {
  if (_profile == USB_PROFILE_GENERIC || gEpIn == 0 || !tud_mounted()) {
    return;
  }
  if (usbd_edpt_busy(0, gEpIn) || !usbd_edpt_claim(0, gEpIn)) {
    return;
  }

  if (_profile == USB_PROFILE_XBOX360) {
    uint16_t wButtons = 0;
    // Hat 1..8 -> XInput D-Pad bits 0..3
    switch (pkt.hat) {
      case 1: wButtons |= 0x0001; break;                  // N
      case 2: wButtons |= 0x0001 | 0x0008; break;         // NE
      case 3: wButtons |= 0x0008; break;                  // E
      case 4: wButtons |= 0x0002 | 0x0008; break;         // SE
      case 5: wButtons |= 0x0002; break;                  // S
      case 6: wButtons |= 0x0002 | 0x0004; break;         // SW
      case 7: wButtons |= 0x0004; break;                  // W
      case 8: wButtons |= 0x0001 | 0x0004; break;         // NW
      default: break;
    }
    if (pkt.buttons & kGpStart)  wButtons |= 0x0010;
    if (pkt.buttons & kGpSelect) wButtons |= 0x0020;
    if (pkt.buttons & kGpL3)     wButtons |= 0x0040;
    if (pkt.buttons & kGpR3)     wButtons |= 0x0080;
    if (pkt.buttons & kGpL1)     wButtons |= 0x0100;
    if (pkt.buttons & kGpR1)     wButtons |= 0x0200;
    if (pkt.buttons & kGpMode)   wButtons |= 0x0400;
    if (pkt.buttons & kGpA)      wButtons |= 0x1000;
    if (pkt.buttons & kGpB)      wButtons |= 0x2000;
    if (pkt.buttons & kGpX)      wButtons |= 0x4000;
    if (pkt.buttons & kGpY)      wButtons |= 0x8000;

    uint8_t lt = trigger8ToU8(pkt.lt);
    uint8_t rt = trigger8ToU8(pkt.rt);
    if ((pkt.buttons & kGpL2) && lt == 0) lt = 255;
    if ((pkt.buttons & kGpR2) && rt == 0) rt = 255;

    int16_t lx = axis8ToXbox16(pkt.lx, false);
    int16_t ly = axis8ToXbox16(pkt.ly, true);   // XInput +Y is Up
    int16_t rx = axis8ToXbox16(pkt.rx, false);
    int16_t ry = axis8ToXbox16(pkt.ry, true);

    memset(gTxBuf, 0, 20);
    gTxBuf[0] = 0x00;
    gTxBuf[1] = 0x14;
    gTxBuf[2] = static_cast<uint8_t>(wButtons & 0xFF);
    gTxBuf[3] = static_cast<uint8_t>((wButtons >> 8) & 0xFF);
    gTxBuf[4] = lt;
    gTxBuf[5] = rt;
    memcpy(gTxBuf + 6, &lx, 2);
    memcpy(gTxBuf + 8, &ly, 2);
    memcpy(gTxBuf + 10, &rx, 2);
    memcpy(gTxBuf + 12, &ry, 2);

    if (!usbd_edpt_xfer(0, gEpIn, gTxBuf, 20, false)) {
      usbd_edpt_release(0, gEpIn);
    }
    return;
  }

  if (_profile == USB_PROFILE_DUALSHOCK4) {
    buildNeutralDs4Report(gTxBuf);
    gTxBuf[1] = axis8ToDs4U8(pkt.lx);
    gTxBuf[2] = axis8ToDs4U8(pkt.ly);
    gTxBuf[3] = axis8ToDs4U8(pkt.rx);
    gTxBuf[4] = axis8ToDs4U8(pkt.ry);

    uint8_t hat = (pkt.hat >= 1 && pkt.hat <= 8) ? static_cast<uint8_t>(pkt.hat - 1) : 0x08;
    uint8_t b5 = hat & 0x0F;
    if (pkt.buttons & kGpX) b5 |= (1u << 4);  // Square
    if (pkt.buttons & kGpA) b5 |= (1u << 5);  // Cross
    if (pkt.buttons & kGpB) b5 |= (1u << 6);  // Circle
    if (pkt.buttons & kGpY) b5 |= (1u << 7);  // Triangle
    gTxBuf[5] = b5;

    uint8_t b6 = 0;
    if (pkt.buttons & kGpL1)     b6 |= (1u << 0);
    if (pkt.buttons & kGpR1)     b6 |= (1u << 1);
    if (pkt.buttons & kGpL2)     b6 |= (1u << 2);
    if (pkt.buttons & kGpR2)     b6 |= (1u << 3);
    if (pkt.buttons & kGpSelect) b6 |= (1u << 4);
    if (pkt.buttons & kGpStart)  b6 |= (1u << 5);
    if (pkt.buttons & kGpL3)     b6 |= (1u << 6);
    if (pkt.buttons & kGpR3)     b6 |= (1u << 7);
    gTxBuf[6] = b6;

    uint8_t b7 = static_cast<uint8_t>((gDs4PacketCounter++ & 0x3Fu) << 2);
    if (pkt.buttons & kGpMode) b7 |= (1u << 0);
    gTxBuf[7] = b7;

    uint8_t lt = trigger8ToU8(pkt.lt);
    uint8_t rt = trigger8ToU8(pkt.rt);
    if ((pkt.buttons & kGpL2) && lt == 0) lt = 255;
    if ((pkt.buttons & kGpR2) && rt == 0) rt = 255;
    gTxBuf[8] = lt;
    gTxBuf[9] = rt;

    if (!usbd_edpt_xfer(0, gEpIn, gTxBuf, 64, false)) {
      usbd_edpt_release(0, gEpIn);
    }
  }
}

void UsbProfiles::releaseGamepad() {
  GamepadStatePacket neutral{};
  neutral.lt = -128;
  neutral.rt = -128;
  neutral.hat = 0;
  sendGamepadState(neutral);
}

}  // namespace hidbridge

extern "C" usbd_class_driver_t const* usbd_app_driver_get_cb(uint8_t* driver_count) {
  if (hidbridge::gActiveProfile == hidbridge::USB_PROFILE_GENERIC) {
    *driver_count = 0;
    return nullptr;
  }
  *driver_count = 1;
  return hidbridge::kGamepadAppDrivers;
}

extern "C" uint16_t const* tud_descriptor_string_cb(uint8_t index, uint16_t langid) {
  (void)langid;
  static uint16_t descStr[127];

  if (index == 0xEE) {
    if (hidbridge::gActiveProfile != hidbridge::USB_PROFILE_XBOX360) {
      return nullptr;
    }
    static const uint16_t kMsOs10String[9] = {
        (TUSB_DESC_STRING << 8) | 18,
        'M', 'S', 'F', 'T', '1', '0', '0',
        static_cast<uint16_t>(hidbridge::kMsOsVendorCode),
    };
    return kMsOs10String;
  }

  if (index == 0) {
    descStr[0] = (TUSB_DESC_STRING << 8) | 4;
    descStr[1] = 0x0409;  // English (United States)
    return descStr;
  }

  const char* s = nullptr;
  switch (index) {
    case 1: s = hidbridge::gManufacturerStr; break;
    case 2: s = hidbridge::gProductStr; break;
    case 3: s = hidbridge::gSerialStr; break;
    case 4: s = "S3 HID Composite"; break;
    case 5:
      s = (hidbridge::gActiveProfile == hidbridge::USB_PROFILE_DUALSHOCK4)
              ? "Wireless Controller"
              : ((hidbridge::gActiveProfile == hidbridge::USB_PROFILE_XBOX360)
                     ? "Xbox 360 Controller"
                     : "TinyUSB Device");
      break;
    default: s = "S3 HID Bridge"; break;
  }

  size_t len = strlen(s);
  if (len > 126) len = 126;
  for (size_t i = 0; i < len; ++i) {
    descStr[1 + i] = static_cast<uint8_t>(s[i]);
  }
  descStr[0] = (TUSB_DESC_STRING << 8) | static_cast<uint16_t>(2 * len + 2);
  return descStr;
}

extern "C" bool __real_tinyusb_vendor_control_request_cb(
    uint8_t rhport, uint8_t stage, tusb_control_request_t const* request);

extern "C" bool __wrap_tinyusb_vendor_control_request_cb(
    uint8_t rhport, uint8_t stage, tusb_control_request_t const* request) {
  if (hidbridge::gActiveProfile != hidbridge::USB_PROFILE_XBOX360 || !request) {
    return __real_tinyusb_vendor_control_request_cb(rhport, stage, request);
  }
  if (request->bRequest != hidbridge::kMsOsVendorCode) {
    return __real_tinyusb_vendor_control_request_cb(rhport, stage, request);
  }
  if (stage != CONTROL_STAGE_SETUP) {
    return true;
  }

  if (request->wIndex == 0x0004) {
    static uint8_t msOsCompatId[40] = {
        0x28, 0x00, 0x00, 0x00,              // dwLength = 40
        0x00, 0x01,                          // bcdVersion = 1.00
        0x04, 0x00,                          // wIndex = Extended Compat ID
        0x01,                                // bCount = 1 function section
        0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
        // Function section 0 (24 bytes):
        0x01,                                // bFirstInterfaceNumber (updated below)
        0x01,                                // reserved
        'X', 'U', 'S', 'B', '1', '0', 0x00, 0x00,
        0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
        0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
    };
    msOsCompatId[16] = (hidbridge::gCustomItfNum != 0xFF) ? hidbridge::gCustomItfNum : 1;
    uint16_t len = min<uint16_t>(request->wLength, sizeof(msOsCompatId));
    return tud_control_xfer(rhport, request, msOsCompatId, len);
  }

  return false;
}
