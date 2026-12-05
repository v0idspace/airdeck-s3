#pragma once

#include <stdint.h>
#include "protocol.h"

namespace hidbridge {

/**
 * Configures USB identity, descriptors, and TinyUSB class driver callbacks for the
 * active controller profile before USB.begin() is invoked.
 */
class UsbProfiles {
 public:
  void configure(UsbControllerProfile profile);
  UsbControllerProfile activeProfile() const { return _profile; }

  void sendGamepadState(const GamepadStatePacket& pkt);
  void releaseGamepad();

 private:
  UsbControllerProfile _profile = USB_PROFILE_GENERIC;
};

extern UsbProfiles gUsbProfiles;

}  // namespace hidbridge
