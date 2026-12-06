#include "hid_bridge.h"

#include <Arduino.h>
#include <string.h>
#include <algorithm>

namespace hidbridge {

namespace {
constexpr size_t kCmdQueueDepth = 96;
constexpr size_t kKbQueueDepth = 48;

int8_t clampInt8(int32_t v) {
  if (v > 127) return 127;
  if (v < -127) return -127;
  return static_cast<int8_t>(v);
}

// Normalizes common mobile smart quotes/dashes to printable ASCII for USB HID US layout.
char mapUtf8CharToAscii(const char* buf, size_t len, size_t& consumed) {
  uint8_t b0 = static_cast<uint8_t>(buf[0]);
  if (b0 < 0x80) {
    consumed = 1;
    return static_cast<char>(b0);
  }
  // 3-byte UTF-8 smart punctuation (E2 80 xx)
  if (len >= 3 && b0 == 0xE2 && static_cast<uint8_t>(buf[1]) == 0x80) {
    uint8_t b2 = static_cast<uint8_t>(buf[2]);
    consumed = 3;
    if (b2 == 0x98 || b2 == 0x99) return '\'';
    if (b2 == 0x9C || b2 == 0x9D) return '"';
    if (b2 == 0x93 || b2 == 0x94) return '-';
    return 0;
  }
  // Non-breaking space (C2 A0)
  if (len >= 2 && b0 == 0xC2 && static_cast<uint8_t>(buf[1]) == 0xA0) {
    consumed = 2;
    return ' ';
  }
  // Skip multi-byte UTF-8 sequence safely
  consumed = 1;
  if ((b0 & 0xE0) == 0xC0 && len >= 2) consumed = 2;
  else if ((b0 & 0xF0) == 0xE0 && len >= 3) consumed = 3;
  else if ((b0 & 0xF8) == 0xF0 && len >= 4) consumed = 4;
  return 0;
}
}  // namespace

HidBridge::HidBridge() = default;

void HidBridge::begin(UsbControllerProfile profile, StatusChangedCallback onStatusChanged) {
  _profile = profile;
  _onStatusChanged = std::move(onStatusChanged);
  _cmdQueue = xQueueCreate(kCmdQueueDepth, sizeof(HidQueueItem));
  _kbQueue = xQueueCreate(kKbQueueDepth, sizeof(KbQueueItem));

  _mouse = new USBHIDMouse();
  if (_profile == USB_PROFILE_GENERIC) {
    _gamepad = new USBHIDGamepad();
  } else {
    _gamepad = nullptr;
  }
  _consumer = new USBHIDConsumerControl();
  _keyboard = new USBHIDKeyboard();

  gUsbProfiles.configure(_profile);
  USB.onEvent(onUsbEvent);
  _keyboard->onEvent(ARDUINO_USB_HID_KEYBOARD_LED_EVENT, onKeyboardLedEvent);

  _mouse->begin();
  if (_gamepad) {
    _gamepad->begin();
  }
  _consumer->begin();
  _keyboard->begin();
  USB.begin();
  _usbMounted = static_cast<bool>(USB);
}

void HidBridge::onUsbEvent(void* arg, esp_event_base_t base, int32_t id, void* data) {
  (void)arg;
  (void)base;
  (void)data;
  extern HidBridge* gHidBridgeInstance;
  auto* self = gHidBridgeInstance;
  if (!self) return;

  switch (id) {
    case ARDUINO_USB_STARTED_EVENT:
      self->_usbMounted = true;
      self->_usbSuspended = false;
      self->_statusDirty = true;
      break;
    case ARDUINO_USB_STOPPED_EVENT:
      self->_usbMounted = false;
      self->_usbSuspended = false;
      self->_panicRequested = true;
      self->_statusDirty = true;
      break;
    case ARDUINO_USB_SUSPEND_EVENT:
      self->_usbSuspended = true;
      self->_panicRequested = true;
      self->_statusDirty = true;
      break;
    case ARDUINO_USB_RESUME_EVENT:
      self->_usbSuspended = false;
      self->_statusDirty = true;
      break;
    default:
      break;
  }
}

void HidBridge::onKeyboardLedEvent(void* arg, esp_event_base_t base, int32_t id, void* data) {
  (void)base;
  (void)id;
  extern HidBridge* gHidBridgeInstance;
  auto* self = gHidBridgeInstance;
  (void)arg;
  if (!self || !data) return;
  auto* ledData = static_cast<arduino_usb_hid_keyboard_event_data_t*>(data);
  if (self->_kbLeds != ledData->leds) {
    self->_kbLeds = ledData->leds;
    self->_statusDirty = true;
  }
}

HidBridge* gHidBridgeInstance = nullptr;

bool HidBridge::enqueuePacket(const uint8_t* data, size_t len, bool highPriority) {
  if (!_cmdQueue || !data || len == 0 || len > sizeof(HidQueueItem::data)) {
    return false;
  }
  HidQueueItem item{};
  item.op = data[0];
  item.len = static_cast<uint8_t>(len);
  memcpy(item.data, data, len);

  if (highPriority) {
    return xQueueSendToFront(_cmdQueue, &item, 0) == pdTRUE;
  }
  return xQueueSend(_cmdQueue, &item, 0) == pdTRUE;
}

bool HidBridge::enqueueKeyTap(uint8_t modifiers, uint8_t hidKey, uint8_t holdMs, uint16_t repeatCount) {
  if (!_kbQueue || hidKey == 0 || repeatCount == 0) {
    return false;
  }
  KbQueueItem item{};
  item.kind = KB_ITEM_TAP;
  item.paramA = modifiers;
  item.hidKey = hidKey;
  item.holdMs = holdMs < 4 ? 4 : (holdMs > 80 ? 80 : holdMs);
  item.countOrLen = repeatCount;
  return xQueueSend(_kbQueue, &item, 0) == pdTRUE;
}

bool HidBridge::enqueueTextBurst(uint8_t delayMs, const uint8_t* utf8, size_t len) {
  if (!_kbQueue || !utf8 || len == 0) {
    return false;
  }
  size_t offset = 0;
  bool allQueued = true;
  while (offset < len) {
    KbQueueItem item{};
    item.kind = KB_ITEM_TEXT;
    item.paramA = delayMs < 2 ? 2 : (delayMs > 50 ? 50 : delayMs);
    size_t chunk = std::min(len - offset, kMaxTextBurstBytes);
    item.countOrLen = static_cast<uint16_t>(chunk);
    memcpy(item.text, utf8 + offset, chunk);
    if (xQueueSend(_kbQueue, &item, 0) != pdTRUE) {
      allQueued = false;
      break;
    }
    offset += chunk;
  }
  return allQueued;
}

void HidBridge::enqueuePanicRelease() {
  _panicRequested = true;
}

void HidBridge::process(uint32_t nowMs) {
  bool mountedNow = static_cast<bool>(USB);
  if (mountedNow != _usbMounted) {
    _usbMounted = mountedNow;
    if (!_usbMounted) {
      _panicRequested = true;
    }
    _statusDirty = true;
  }

  if (_panicRequested) {
    _panicRequested = false;
    executeReleaseAll();
  }

  drainCommandQueue(nowMs);
  processKeyboardQueue(nowMs);

  if (_statusDirty) {
    _statusDirty = false;
    notifyStatusChanged();
  }
}

void HidBridge::flushPendingMouse(int32_t dx, int32_t dy, int32_t wheel, int32_t pan) {
  if (!_usbMounted || _usbSuspended) {
    return;
  }
  while (dx != 0 || dy != 0 || wheel != 0 || pan != 0) {
    int8_t sx = clampInt8(dx);
    int8_t sy = clampInt8(dy);
    int8_t sw = clampInt8(wheel);
    int8_t sp = clampInt8(pan);
    if (_mouse) _mouse->move(sx, sy, sw, sp);
    dx -= sx;
    dy -= sy;
    wheel -= sw;
    pan -= sp;
  }
}

void HidBridge::drainCommandQueue(uint32_t nowMs) {
  (void)nowMs;
  if (!_cmdQueue) return;

  HidQueueItem item{};
  int32_t accDx = 0;
  int32_t accDy = 0;
  int32_t accWheel = 0;
  int32_t accPan = 0;
  bool hasAccMouse = false;

  auto flushAcc = [&]() {
    if (hasAccMouse) {
      flushPendingMouse(accDx, accDy, accWheel, accPan);
      accDx = accDy = accWheel = accPan = 0;
      hasAccMouse = false;
    }
  };

  while (xQueueReceive(_cmdQueue, &item, 0) == pdTRUE) {
    if (_panicRequested) {
      _panicRequested = false;
      hasAccMouse = false;
      accDx = accDy = accWheel = accPan = 0;
      executeReleaseAll();
      continue;
    }

    switch (item.op) {
      case OP_MOUSE_MOVE: {
        if (item.len != sizeof(MouseMovePacket)) break;
        MouseMovePacket pkt{};
        memcpy(&pkt, item.data, sizeof(pkt));
        if (_mouseButtons != pkt.buttons) {
          flushAcc();
          _mouseButtons = pkt.buttons;
          if (_usbMounted && !_usbSuspended && _mouse) {
            _mouse->buttons(_mouseButtons);
          }
        }
        accDx += pkt.dx;
        accDy += pkt.dy;
        accWheel += pkt.wheel;
        accPan += pkt.pan;
        hasAccMouse = true;
        break;
      }

      case OP_MOUSE_BUTTONS: {
        if (item.len != sizeof(MouseButtonsPacket)) break;
        flushAcc();
        MouseButtonsPacket pkt{};
        memcpy(&pkt, item.data, sizeof(pkt));
        if (_mouseButtons != pkt.buttons) {
          _mouseButtons = pkt.buttons;
          if (_usbMounted && !_usbSuspended && _mouse) {
            _mouse->buttons(_mouseButtons);
          }
        }
        break;
      }

      case OP_KB_RAW_REPORT: {
        if (item.len != sizeof(KeyboardRawPacket)) break;
        flushAcc();
        if (!_usbMounted || _usbSuspended || !_keyboard) break;
        KeyboardRawPacket pkt{};
        memcpy(&pkt, item.data, sizeof(pkt));
        KeyReport rep{};
        rep.modifiers = pkt.modifiers;
        rep.reserved = 0;
        memcpy(rep.keys, pkt.keys, 6);
        _keyboard->sendReport(&rep);
        break;
      }

      case OP_KB_TAP: {
        if (item.len != sizeof(KeyboardTapPacket)) break;
        KeyboardTapPacket pkt{};
        memcpy(&pkt, item.data, sizeof(pkt));
        enqueueKeyTap(pkt.modifiers, pkt.hidKey, pkt.holdMs, 1);
        break;
      }

      case OP_GAMEPAD_STATE: {
        if (item.len != sizeof(GamepadStatePacket)) break;
        flushAcc();
        if (!_usbMounted || _usbSuspended) break;
        GamepadStatePacket pkt{};
        memcpy(&pkt, item.data, sizeof(pkt));
        if (_profile == USB_PROFILE_GENERIC) {
          if (_gamepad) {
            _gamepad->send(pkt.lx, pkt.ly, pkt.rx, pkt.ry, pkt.lt, pkt.rt, pkt.hat, pkt.buttons);
          }
        } else {
          gUsbProfiles.sendGamepadState(pkt);
        }
        break;
      }

      case OP_CONSUMER_CTL: {
        if (item.len != sizeof(ConsumerCtlPacket)) break;
        flushAcc();
        if (!_usbMounted || _usbSuspended || !_consumer) break;
        ConsumerCtlPacket pkt{};
        memcpy(&pkt, item.data, sizeof(pkt));
        if (pkt.action == CONSUMER_TAP) {
          _consumer->press(pkt.usageId);
          vTaskDelay(pdMS_TO_TICKS(18));
          _consumer->release();
          _heldConsumerUsage = 0;
        } else if (pkt.action == CONSUMER_PRESS) {
          _consumer->press(pkt.usageId);
          _heldConsumerUsage = pkt.usageId;
        } else {
          _consumer->release();
          _heldConsumerUsage = 0;
        }
        break;
      }

      case OP_PANIC_RELEASE:
        hasAccMouse = false;
        accDx = accDy = accWheel = accPan = 0;
        executeReleaseAll();
        break;

      default:
        break;
    }
  }

  flushAcc();
}

void HidBridge::processKeyboardQueue(uint32_t nowMs) {
  if (!_hasActiveKb) {
    if (_kbQueue && xQueueReceive(_kbQueue, &_activeKb, 0) == pdTRUE) {
      _activeKbPos = 0;
      _kbTapPressed = false;
      _hasActiveKb = true;
      if (static_cast<int32_t>(nowMs - _nextKbActionAtMs) < 0) {
        return;
      }
      _nextKbActionAtMs = nowMs;
    } else {
      return;
    }
  }

  if (static_cast<int32_t>(nowMs - _nextKbActionAtMs) < 0) {
    return;
  }

  if (!_usbMounted || _usbSuspended || !_keyboard) {
    _hasActiveKb = false;
    _kbTapPressed = false;
    return;
  }

  if (_activeKb.kind == KB_ITEM_TAP) {
    if (!_kbTapPressed) {
      if (_activeKb.countOrLen == 0) {
        _hasActiveKb = false;
        return;
      }
      KeyReport rep{};
      rep.modifiers = _activeKb.paramA;
      rep.keys[0] = _activeKb.hidKey;
      _keyboard->sendReport(&rep);
      _kbTapPressed = true;
      _nextKbActionAtMs = nowMs + _activeKb.holdMs;
    } else {
      KeyReport clear{};
      _keyboard->sendReport(&clear);
      _kbTapPressed = false;
      if (_activeKb.countOrLen > 0) {
        _activeKb.countOrLen--;
      }
      _nextKbActionAtMs = nowMs + 4;
      if (_activeKb.countOrLen == 0) {
        _hasActiveKb = false;
      }
    }
    return;
  }

  if (_activeKbPos < _activeKb.countOrLen) {
    size_t consumed = 1;
    char ch = mapUtf8CharToAscii(
      _activeKb.text + _activeKbPos,
      _activeKb.countOrLen - _activeKbPos,
      consumed
    );
    _activeKbPos += static_cast<uint16_t>(consumed);

    if (ch != 0 && ch != '\r') {
      _keyboard->write(static_cast<uint8_t>(ch));
    }
    _nextKbActionAtMs = nowMs + _activeKb.paramA;
  }

  if (_activeKbPos >= _activeKb.countOrLen) {
    _hasActiveKb = false;
  }
}

void HidBridge::executeReleaseAll() {
  _hasActiveKb = false;
  _kbTapPressed = false;
  if (_kbQueue) {
    xQueueReset(_kbQueue);
  }
  _mouseButtons = 0;
  _heldConsumerUsage = 0;

  if (_usbMounted && !_usbSuspended) {
    if (_keyboard) _keyboard->releaseAll();
    if (_mouse) _mouse->buttons(0);
    if (_profile == USB_PROFILE_GENERIC) {
      if (_gamepad) _gamepad->send(0, 0, 0, 0, -128, -128, HAT_CENTER, 0);
    } else {
      gUsbProfiles.releaseGamepad();
    }
    if (_consumer) _consumer->release();
  }
}

void HidBridge::notifyStatusChanged() {
  if (_onStatusChanged) {
    _onStatusChanged();
  }
}

}  // namespace hidbridge
