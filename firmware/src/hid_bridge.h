#pragma once

#include <stdint.h>
#include <stddef.h>
#include <functional>

#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>

#include "USB.h"
#include "USBHID.h"
#include "USBHIDMouse.h"
#include "USBHIDGamepad.h"
#include "USBHIDConsumerControl.h"
#include "USBHIDKeyboard.h"

#include "protocol.h"
#include "usb_profiles.h"

namespace hidbridge {

struct HidQueueItem {
  uint8_t op;
  uint8_t len;
  uint8_t data[12];
};

enum KbQueueItemKind : uint8_t {
  KB_ITEM_TAP = 0,
  KB_ITEM_TEXT = 1,
};

struct KbQueueItem {
  KbQueueItemKind kind;
  uint8_t paramA;      // modifiers (tap) or delayMs (text)
  uint8_t hidKey;      // hidKey (tap)
  uint8_t holdMs;      // holdMs (tap)
  uint16_t countOrLen; // remaining repeat taps or text byte length
  char text[kMaxTextBurstBytes];
};

class HidBridge {
 public:
  using StatusChangedCallback = std::function<void()>;

  HidBridge();

  void begin(UsbControllerProfile profile, StatusChangedCallback onStatusChanged);
  void process(uint32_t nowMs);

  bool enqueuePacket(const uint8_t* data, size_t len, bool highPriority = false);
  bool enqueueKeyTap(uint8_t modifiers, uint8_t hidKey, uint8_t holdMs, uint16_t repeatCount = 1);
  bool enqueueTextBurst(uint8_t delayMs, const uint8_t* utf8, size_t len);
  void enqueuePanicRelease();

  bool isUsbMounted() const { return _usbMounted; }
  bool isUsbSuspended() const { return _usbSuspended; }
  uint8_t keyboardLeds() const { return _kbLeds; }
  UsbControllerProfile usbProfile() const { return _profile; }

 private:
  static void onUsbEvent(void* arg, esp_event_base_t base, int32_t id, void* data);
  static void onKeyboardLedEvent(void* arg, esp_event_base_t base, int32_t id, void* data);

  void drainCommandQueue(uint32_t nowMs);
  void flushPendingMouse(int32_t dx, int32_t dy, int32_t wheel, int32_t pan);
  void processKeyboardQueue(uint32_t nowMs);
  void executeReleaseAll();
  void notifyStatusChanged();

  // Allocated lazily in begin() after reading saved USB profile from NVS so
  // USBHIDGamepad only registers in Generic mode and Keyboard keeps REPORT protocol.
  USBHIDMouse* _mouse = nullptr;
  USBHIDGamepad* _gamepad = nullptr;
  USBHIDConsumerControl* _consumer = nullptr;
  USBHIDKeyboard* _keyboard = nullptr;
  UsbControllerProfile _profile = USB_PROFILE_GENERIC;

  QueueHandle_t _cmdQueue = nullptr;
  QueueHandle_t _kbQueue = nullptr;

  volatile bool _usbMounted = false;
  volatile bool _usbSuspended = false;
  volatile uint8_t _kbLeds = 0;
  volatile bool _statusDirty = false;
  volatile bool _panicRequested = false;

  uint8_t _mouseButtons = 0;
  uint16_t _heldConsumerUsage = 0;

  // Non-blocking ordered keyboard state machine (single taps, repeats, and text bursts stay strictly FIFO)
  KbQueueItem _activeKb{};
  uint16_t _activeKbPos = 0;
  bool _hasActiveKb = false;
  bool _kbTapPressed = false;
  uint32_t _nextKbActionAtMs = 0;

  StatusChangedCallback _onStatusChanged;
};

}  // namespace hidbridge
