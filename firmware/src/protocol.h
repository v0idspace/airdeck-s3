#pragma once

#include <stdint.h>
#include <stddef.h>

namespace hidbridge {

// Custom 128-bit GATT UUIDs for the S3 HID Bridge service.
constexpr const char* kBleDeviceName = "S3 HID Bridge";
constexpr const char* kServiceUuid = "a7e40001-3b72-4a9c-b81d-9c54e8120000";
constexpr const char* kCharFastInputUuid = "a7e40002-3b72-4a9c-b81d-9c54e8120000";
constexpr const char* kCharReliableCmdUuid = "a7e40003-3b72-4a9c-b81d-9c54e8120000";
constexpr const char* kCharHostStatusUuid = "a7e40004-3b72-4a9c-b81d-9c54e8120000";

enum Opcode : uint8_t {
  OP_MOUSE_MOVE = 0x01,
  OP_MOUSE_BUTTONS = 0x02,
  OP_KB_RAW_REPORT = 0x03,
  OP_KB_TAP = 0x04,
  OP_TEXT_BURST = 0x05,
  OP_GAMEPAD_STATE = 0x06,
  OP_CONSUMER_CTL = 0x07,
  OP_PANIC_RELEASE = 0x08,
  OP_CONFIG = 0x09,
  OP_SET_CONTROLLER_PROFILE = 0x0A,
  OP_KB_TAP_REPEAT = 0x0B,
  OP_HOST_STATUS = 0x80,
};

constexpr uint8_t kHostCapKbRepeatTap = 0x01;

enum UsbControllerProfile : uint8_t {
  USB_PROFILE_GENERIC = 0,
  USB_PROFILE_XBOX360 = 1,
  USB_PROFILE_DUALSHOCK4 = 2,
};

enum ConsumerAction : uint8_t {
  CONSUMER_TAP = 0,
  CONSUMER_PRESS = 1,
  CONSUMER_RELEASE = 2,
};

struct __attribute__((packed)) MouseMovePacket {
  uint8_t op;
  int8_t dx;
  int8_t dy;
  int8_t wheel;
  int8_t pan;
  uint8_t buttons;
};
static_assert(sizeof(MouseMovePacket) == 6, "MouseMovePacket size mismatch");

struct __attribute__((packed)) MouseButtonsPacket {
  uint8_t op;
  uint8_t buttons;
};
static_assert(sizeof(MouseButtonsPacket) == 2, "MouseButtonsPacket size mismatch");

struct __attribute__((packed)) KeyboardRawPacket {
  uint8_t op;
  uint8_t modifiers;
  uint8_t keys[6];
};
static_assert(sizeof(KeyboardRawPacket) == 8, "KeyboardRawPacket size mismatch");

struct __attribute__((packed)) KeyboardTapPacket {
  uint8_t op;
  uint8_t modifiers;
  uint8_t hidKey;
  uint8_t holdMs;
};
static_assert(sizeof(KeyboardTapPacket) == 4, "KeyboardTapPacket size mismatch");

struct __attribute__((packed)) KeyboardTapRepeatPacket {
  uint8_t op;
  uint8_t modifiers;
  uint8_t hidKey;
  uint8_t holdMs;
  uint16_t count;
};
static_assert(sizeof(KeyboardTapRepeatPacket) == 6, "KeyboardTapRepeatPacket size mismatch");

struct __attribute__((packed)) GamepadStatePacket {
  uint8_t op;
  int8_t lx;
  int8_t ly;
  int8_t rx;
  int8_t ry;
  int8_t lt;
  int8_t rt;
  uint8_t hat;
  uint32_t buttons;
};
static_assert(sizeof(GamepadStatePacket) == 12, "GamepadStatePacket size mismatch");

struct __attribute__((packed)) ConsumerCtlPacket {
  uint8_t op;
  uint16_t usageId;
  uint8_t action;
};
static_assert(sizeof(ConsumerCtlPacket) == 4, "ConsumerCtlPacket size mismatch");

struct __attribute__((packed)) ConfigPacket {
  uint8_t op;
  uint8_t ledBrightness;
  uint8_t reserved;
};
static_assert(sizeof(ConfigPacket) == 3, "ConfigPacket size mismatch");

struct __attribute__((packed)) ControllerProfilePacket {
  uint8_t op;
  uint8_t profile;
};
static_assert(sizeof(ControllerProfilePacket) == 2, "ControllerProfilePacket size mismatch");

struct __attribute__((packed)) HostStatusPacket {
  uint8_t op;
  uint8_t usbMounted;
  uint8_t usbSuspended;
  uint8_t kbLeds;
  uint8_t linkEncrypted;
  uint8_t usbProfile;
  uint8_t capabilities;
};
static_assert(sizeof(HostStatusPacket) == 7, "HostStatusPacket size mismatch");

constexpr size_t kMaxTextBurstBytes = 200;

}  // namespace hidbridge
