#pragma once

#include <stdint.h>
#include <stddef.h>
#include <functional>

#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLESecurity.h>

#include "hid_bridge.h"
#include "status_hardware.h"
#include "protocol.h"

namespace hidbridge {

class BleHidServer {
 public:
  using ConfigCallback = std::function<void(uint8_t ledBrightness)>;
  using ProfileCallback = std::function<void(UsbControllerProfile profile)>;

  void begin(HidBridge* hid, StatusHardware* hw, ConfigCallback onConfig, ProfileCallback onProfile);
  void notifyHostStatus();
  void clearAllBonds();

  bool isConnected() const { return _connected; }
  bool isEncrypted() const { return _encrypted; }

 private:
  class ServerCallbacks;
  class SecurityCallbacks;
  class FastInputCallbacks;
  class ReliableCmdCallbacks;

  void handleConnect(BLEServer* server, ble_gap_conn_desc* desc);
  void handleDisconnect();
  void handleAuthComplete(ble_gap_conn_desc* desc, int status);
  void handleFastInputWrite(const uint8_t* data, size_t len);
  void handleReliableCmdWrite(const uint8_t* data, size_t len);
  void updateStatusCharacteristicValue();

  HidBridge* _hid = nullptr;
  StatusHardware* _hw = nullptr;
  ConfigCallback _onConfig;
  ProfileCallback _onProfile;

  BLEServer* _server = nullptr;
  BLECharacteristic* _charFastInput = nullptr;
  BLECharacteristic* _charReliableCmd = nullptr;
  BLECharacteristic* _charHostStatus = nullptr;

  volatile bool _connected = false;
  volatile bool _encrypted = false;
  uint16_t _connHandle = BLE_HS_CONN_HANDLE_NONE;
};

}  // namespace hidbridge
