#pragma once

#include <stdint.h>

namespace hidbridge {

enum class ButtonEvent : uint8_t {
  NONE = 0,
  SHORT_PRESS_PANIC,
  LONG_PRESS_CLEAR_BONDS,
};

struct LinkVisualState {
  bool usbMounted = false;
  bool usbSuspended = false;
  bool bleConnected = false;
  bool bleEncrypted = false;
};

class StatusHardware {
 public:
  void begin(uint8_t initialBrightness);
  void setBrightness(uint8_t brightness);
  uint8_t brightness() const { return _brightness; }

  void setLinkState(const LinkVisualState& state);
  void pulseActivity();
  void triggerPanicFlash();
  void triggerBondClearFlash();

  ButtonEvent pollButton(uint32_t nowMs);
  void updateLed(uint32_t nowMs);

 private:
  void writeLed(uint8_t r, uint8_t g, uint8_t b);

  uint8_t _brightness = 36;
  LinkVisualState _linkState{};
  uint32_t _lastLedUpdateMs = 0;
  uint32_t _activityUntilMs = 0;
  uint32_t _alertUntilMs = 0;
  uint8_t _alertMode = 0;  // 1 = panic red, 2 = bond clear magenta

  bool _btnLastRaw = true;
  bool _btnStablePressed = false;
  bool _longPressFired = false;
  uint32_t _btnDebounceMs = 0;
  uint32_t _btnPressedAtMs = 0;
};

}  // namespace hidbridge
