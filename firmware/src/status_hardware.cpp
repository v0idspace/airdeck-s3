#include "status_hardware.h"

#include <Arduino.h>
#include <math.h>
#include "esp32-hal-rgb-led.h"

#ifndef SUPERMINI_LED_PIN
#define SUPERMINI_LED_PIN 48
#endif

#ifndef SUPERMINI_LED_ORDER
#define SUPERMINI_LED_ORDER LED_COLOR_ORDER_GRB
#endif

#ifndef BOOT_BTN_PIN
#define BOOT_BTN_PIN 0
#endif

namespace hidbridge {

namespace {
constexpr uint32_t kDebounceMs = 35;
constexpr uint32_t kLongPressMs = 3000;
constexpr uint32_t kLedFrameMs = 25;

uint8_t scaleChannel(uint8_t value, uint8_t brightness) {
  return static_cast<uint8_t>((static_cast<uint16_t>(value) * brightness) / 255U);
}
}  // namespace

void StatusHardware::begin(uint8_t initialBrightness) {
  _brightness = initialBrightness;
  pinMode(BOOT_BTN_PIN, INPUT_PULLUP);
  writeLed(0, 0, 0);
}

void StatusHardware::setBrightness(uint8_t brightness) {
  _brightness = brightness;
}

void StatusHardware::setLinkState(const LinkVisualState& state) {
  _linkState = state;
}

void StatusHardware::pulseActivity() {
  _activityUntilMs = millis() + 45;
}

void StatusHardware::triggerPanicFlash() {
  _alertMode = 1;
  _alertUntilMs = millis() + 450;
}

void StatusHardware::triggerBondClearFlash() {
  _alertMode = 2;
  _alertUntilMs = millis() + 900;
}

ButtonEvent StatusHardware::pollButton(uint32_t nowMs) {
  bool rawHigh = digitalRead(BOOT_BTN_PIN) != LOW;
  if (rawHigh != _btnLastRaw) {
    _btnLastRaw = rawHigh;
    _btnDebounceMs = nowMs;
  }

  if (nowMs - _btnDebounceMs < kDebounceMs) {
    return ButtonEvent::NONE;
  }

  bool pressed = !rawHigh;
  if (pressed && !_btnStablePressed) {
    _btnStablePressed = true;
    _btnPressedAtMs = nowMs;
    _longPressFired = false;
  } else if (pressed && _btnStablePressed && !_longPressFired) {
    if (nowMs - _btnPressedAtMs >= kLongPressMs) {
      _longPressFired = true;
      return ButtonEvent::LONG_PRESS_CLEAR_BONDS;
    }
  } else if (!pressed && _btnStablePressed) {
    _btnStablePressed = false;
    if (!_longPressFired) {
      return ButtonEvent::SHORT_PRESS_PANIC;
    }
  }

  return ButtonEvent::NONE;
}

void StatusHardware::updateLed(uint32_t nowMs) {
  if (nowMs - _lastLedUpdateMs < kLedFrameMs) {
    return;
  }
  _lastLedUpdateMs = nowMs;

  if (_brightness == 0) {
    writeLed(0, 0, 0);
    return;
  }

  if (nowMs < _alertUntilMs) {
    bool onPhase = ((nowMs / 100) % 2) == 0;
    if (!onPhase) {
      writeLed(0, 0, 0);
      return;
    }
    if (_alertMode == 2) {
      writeLed(scaleChannel(220, _brightness), 0, scaleChannel(255, _brightness));
    } else {
      writeLed(scaleChannel(255, _brightness), 0, 0);
    }
    return;
  }

  if (!_linkState.usbMounted || _linkState.usbSuspended) {
    // Amber breathing while waiting for USB host enumeration or suspended.
    float wave = 0.25f + 0.75f * (0.5f * (1.0f + sinf(static_cast<float>(nowMs) * 0.003f)));
    uint8_t r = scaleChannel(static_cast<uint8_t>(240.0f * wave), _brightness);
    uint8_t g = scaleChannel(static_cast<uint8_t>(110.0f * wave), _brightness);
    writeLed(r, g, 0);
    return;
  }

  if (!_linkState.bleConnected) {
    // Blue pulse when USB is ready and BLE is advertising for phone.
    float wave = 0.20f + 0.80f * (0.5f * (1.0f + sinf(static_cast<float>(nowMs) * 0.0045f)));
    uint8_t g = scaleChannel(static_cast<uint8_t>(60.0f * wave), _brightness);
    uint8_t b = scaleChannel(static_cast<uint8_t>(255.0f * wave), _brightness);
    writeLed(0, g, b);
    return;
  }

  if (nowMs < _activityUntilMs) {
    // Crisp cyan flash on HID report transmission.
    writeLed(0, scaleChannel(220, _brightness), scaleChannel(255, _brightness));
    return;
  }

  if (_linkState.bleEncrypted) {
    // Steady emerald at calm idle level when encrypted & linked.
    uint8_t dim = static_cast<uint8_t>(_brightness / 2);
    if (dim == 0) dim = 1;
    writeLed(0, scaleChannel(210, dim), scaleChannel(55, dim));
  } else {
    // Unencrypted pairing-in-progress teal blink.
    bool onPhase = ((nowMs / 180) % 2) == 0;
    writeLed(0, onPhase ? scaleChannel(180, _brightness) : 0, onPhase ? scaleChannel(180, _brightness) : 0);
  }
}

void StatusHardware::writeLed(uint8_t r, uint8_t g, uint8_t b) {
  rgbLedWriteOrdered(SUPERMINI_LED_PIN, SUPERMINI_LED_ORDER, r, g, b);
}

}  // namespace hidbridge
