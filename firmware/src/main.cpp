#include <Arduino.h>
#include <Preferences.h>

#include "hid_bridge.h"
#include "ble_hid_server.h"
#include "status_hardware.h"

namespace hidbridge {
extern HidBridge* gHidBridgeInstance;
}

namespace {
Preferences gPrefs;
hidbridge::StatusHardware gStatusHw;
hidbridge::HidBridge gHidBridge;
hidbridge::BleHidServer gBleServer;

constexpr const char* kPrefsNs = "hidbridge";
constexpr const char* kPrefsLedKey = "led_bright";
constexpr const char* kPrefsProfileKey = "usb_profile";

volatile bool gPendingRestart = false;
uint32_t gRestartAtMs = 0;

void syncVisualState() {
  hidbridge::LinkVisualState state{};
  state.usbMounted = gHidBridge.isUsbMounted();
  state.usbSuspended = gHidBridge.isUsbSuspended();
  state.bleConnected = gBleServer.isConnected();
  state.bleEncrypted = gBleServer.isEncrypted();
  gStatusHw.setLinkState(state);
}
}  // namespace

void setup() {
  Serial.begin(115200);

  gPrefs.begin(kPrefsNs, false);
  uint8_t ledBrightness = gPrefs.getUChar(kPrefsLedKey, 36);
  uint8_t rawProfile = gPrefs.getUChar(kPrefsProfileKey, hidbridge::USB_PROFILE_GENERIC);
  if (rawProfile > hidbridge::USB_PROFILE_DUALSHOCK4) {
    rawProfile = hidbridge::USB_PROFILE_GENERIC;
  }
  auto activeProfile = static_cast<hidbridge::UsbControllerProfile>(rawProfile);

  hidbridge::gHidBridgeInstance = &gHidBridge;
  gStatusHw.begin(ledBrightness);

  gHidBridge.begin(activeProfile, []() {
    gBleServer.notifyHostStatus();
  });

  gBleServer.begin(
      &gHidBridge,
      &gStatusHw,
      [](uint8_t newBrightness) {
        gStatusHw.setBrightness(newBrightness);
        gPrefs.putUChar(kPrefsLedKey, newBrightness);
      },
      [](hidbridge::UsbControllerProfile requestedProfile) {
        gPrefs.putUChar(kPrefsProfileKey, static_cast<uint8_t>(requestedProfile));
        if (requestedProfile != gHidBridge.usbProfile() && !gPendingRestart) {
          gStatusHw.triggerPanicFlash();
          gPendingRestart = true;
          gRestartAtMs = millis() + 200;
        }
      });

  syncVisualState();
}

void loop() {
  uint32_t nowMs = millis();

  if (gPendingRestart && static_cast<int32_t>(nowMs - gRestartAtMs) >= 0) {
    gPendingRestart = false;
    gHidBridge.enqueuePanicRelease();
    vTaskDelay(pdMS_TO_TICKS(40));
    esp_restart();
  }

  gHidBridge.process(nowMs);

  switch (gStatusHw.pollButton(nowMs)) {
    case hidbridge::ButtonEvent::SHORT_PRESS_PANIC:
      gHidBridge.enqueuePanicRelease();
      gStatusHw.triggerPanicFlash();
      break;
    case hidbridge::ButtonEvent::LONG_PRESS_CLEAR_BONDS:
      gBleServer.clearAllBonds();
      gStatusHw.triggerBondClearFlash();
      break;
    case hidbridge::ButtonEvent::NONE:
      break;
  }

  syncVisualState();
  gStatusHw.updateLed(nowMs);

  vTaskDelay(pdMS_TO_TICKS(1));
}
