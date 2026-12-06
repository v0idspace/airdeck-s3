#include "ble_hid_server.h"

#include <Arduino.h>
#include <string.h>
#include <host/ble_hs.h>

#include "esp32-hal-bt.h"

namespace hidbridge {

class BleHidServer::ServerCallbacks final : public BLEServerCallbacks {
 public:
  explicit ServerCallbacks(BleHidServer* owner) : _owner(owner) {}

  void onConnect(BLEServer* pServer, ble_gap_conn_desc* desc) override {
    _owner->handleConnect(pServer, desc);
  }

  void onDisconnect(BLEServer* pServer, ble_gap_conn_desc* desc) override {
    (void)pServer;
    (void)desc;
    _owner->handleDisconnect();
  }

 private:
  BleHidServer* _owner;
};

class BleHidServer::SecurityCallbacks final : public BLESecurityCallbacks {
 public:
  explicit SecurityCallbacks(BleHidServer* owner) : _owner(owner) {}

  bool onSecurityRequest() override { return true; }

  void onAuthenticationComplete(ble_gap_conn_desc* desc, int status) override {
    _owner->handleAuthComplete(desc, status);
  }

 private:
  BleHidServer* _owner;
};

class BleHidServer::FastInputCallbacks final : public BLECharacteristicCallbacks {
 public:
  explicit FastInputCallbacks(BleHidServer* owner) : _owner(owner) {}

  void onWrite(BLECharacteristic* pCharacteristic, ble_gap_conn_desc* desc) override {
    (void)desc;
    size_t len = pCharacteristic->getLength();
    const uint8_t* data = pCharacteristic->getData();
    _owner->handleFastInputWrite(data, len);
  }

 private:
  BleHidServer* _owner;
};

class BleHidServer::ReliableCmdCallbacks final : public BLECharacteristicCallbacks {
 public:
  explicit ReliableCmdCallbacks(BleHidServer* owner) : _owner(owner) {}

  void onWrite(BLECharacteristic* pCharacteristic, ble_gap_conn_desc* desc) override {
    (void)desc;
    size_t len = pCharacteristic->getLength();
    const uint8_t* data = pCharacteristic->getData();
    _owner->handleReliableCmdWrite(data, len);
  }

 private:
  BleHidServer* _owner;
};

void BleHidServer::begin(
    HidBridge* hid, StatusHardware* hw, ConfigCallback onConfig, ProfileCallback onProfile) {
  _hid = hid;
  _hw = hw;
  _onConfig = std::move(onConfig);
  _onProfile = std::move(onProfile);

  BLEDevice::init(kBleDeviceName);
  BLEDevice::setMTU(256);
  BLEDevice::setPower(ESP_PWR_LVL_P9);

  // JustWorks + Bonding + LE Secure Connections; defer auth until protected char access
  // so Android completes service discovery cleanly before bonding triggers.
  BLESecurity::setCapability(ESP_IO_CAP_NONE);
  BLESecurity::setAuthenticationMode(true, false, true);
  BLESecurity::setForceAuthentication(false);
  BLEDevice::setSecurityCallbacks(new SecurityCallbacks(this));

  _server = BLEDevice::createServer();
  _server->setCallbacks(new ServerCallbacks(this));

  BLEService* service = _server->createService(BLEUUID(kServiceUuid), 20);

  _charFastInput = service->createCharacteristic(
      kCharFastInputUuid,
      BLECharacteristic::PROPERTY_WRITE_NR |
          BLECharacteristic::PROPERTY_WRITE |
          BLECharacteristic::PROPERTY_WRITE_ENC
  );
  _charFastInput->setCallbacks(new FastInputCallbacks(this));

  _charReliableCmd = service->createCharacteristic(
      kCharReliableCmdUuid,
      BLECharacteristic::PROPERTY_WRITE |
          BLECharacteristic::PROPERTY_WRITE_ENC
  );
  _charReliableCmd->setCallbacks(new ReliableCmdCallbacks(this));

  _charHostStatus = service->createCharacteristic(
      kCharHostStatusUuid,
      BLECharacteristic::PROPERTY_READ |
          BLECharacteristic::PROPERTY_READ_ENC |
          BLECharacteristic::PROPERTY_NOTIFY
  );
  updateStatusCharacteristicValue();

  service->start();
  _server->start();

  BLEAdvertising* advertising = BLEDevice::getAdvertising();
  advertising->addServiceUUID(kServiceUuid);
  advertising->setScanResponse(true);
  advertising->setMinPreferred(0x06);  // 7.5 ms
  advertising->setMaxPreferred(0x12);  // 22.5 ms
  BLEDevice::startAdvertising();
}

void BleHidServer::handleConnect(BLEServer* server, ble_gap_conn_desc* desc) {
  _connected = true;
  _connHandle = desc ? desc->conn_handle : BLE_HS_CONN_HANDLE_NONE;
  _encrypted = desc ? (desc->sec_state.encrypted != 0) : false;

  if (desc && server) {
    // Request tightest 7.5-11.25ms connection interval for high-rate gyro/trackpad smoothing.
    server->requestConnParams(desc->conn_handle, 6, 9, 0, 400);
  }
  updateStatusCharacteristicValue();
}

void BleHidServer::handleDisconnect() {
  _connected = false;
  _encrypted = false;
  _connHandle = BLE_HS_CONN_HANDLE_NONE;
  if (_hid) {
    _hid->enqueuePanicRelease();
  }
  BLEDevice::startAdvertising();
}

void BleHidServer::handleAuthComplete(ble_gap_conn_desc* desc, int status) {
  if (status == 0 && desc) {
    _encrypted = desc->sec_state.encrypted != 0;
  } else {
    _encrypted = false;
  }
  notifyHostStatus();
}

void BleHidServer::handleFastInputWrite(const uint8_t* data, size_t len) {
  if (!_hid || !data || len == 0) return;
  uint8_t op = data[0];
  if (op == OP_MOUSE_MOVE || op == OP_MOUSE_BUTTONS || op == OP_KB_RAW_REPORT ||
      op == OP_GAMEPAD_STATE || op == OP_CONSUMER_CTL) {
    _hid->enqueuePacket(data, len);
    if (_hw) {
      _hw->pulseActivity();
    }
  }
}

void BleHidServer::handleReliableCmdWrite(const uint8_t* data, size_t len) {
  if (!_hid || !data || len == 0) return;
  uint8_t op = data[0];

  switch (op) {
    case OP_KB_TAP:
      if (len == sizeof(KeyboardTapPacket)) {
        KeyboardTapPacket pkt{};
        memcpy(&pkt, data, sizeof(pkt));
        _hid->enqueueKeyTap(pkt.modifiers, pkt.hidKey, pkt.holdMs, 1);
        if (_hw) _hw->pulseActivity();
      }
      break;

    case OP_KB_TAP_REPEAT:
      if (len == sizeof(KeyboardTapRepeatPacket)) {
        KeyboardTapRepeatPacket pkt{};
        memcpy(&pkt, data, sizeof(pkt));
        _hid->enqueueKeyTap(pkt.modifiers, pkt.hidKey, pkt.holdMs, pkt.count);
        if (_hw) _hw->pulseActivity();
      }
      break;

    case OP_CONSUMER_CTL:
      _hid->enqueuePacket(data, len);
      if (_hw) _hw->pulseActivity();
      break;

    case OP_TEXT_BURST:
      if (len >= 3) {
        _hid->enqueueTextBurst(data[1], data + 2, len - 2);
        if (_hw) _hw->pulseActivity();
      }
      break;

    case OP_PANIC_RELEASE:
      _hid->enqueuePanicRelease();
      if (_hw) _hw->triggerPanicFlash();
      break;

    case OP_CONFIG:
      if (len >= sizeof(ConfigPacket)) {
        ConfigPacket cfg{};
        memcpy(&cfg, data, sizeof(cfg));
        if (_onConfig) {
          _onConfig(cfg.ledBrightness);
        }
      }
      break;

    case OP_SET_CONTROLLER_PROFILE:
      if (len >= sizeof(ControllerProfilePacket)) {
        ControllerProfilePacket pkt{};
        memcpy(&pkt, data, sizeof(pkt));
        if (pkt.profile <= USB_PROFILE_DUALSHOCK4 && _onProfile) {
          _onProfile(static_cast<UsbControllerProfile>(pkt.profile));
        }
      }
      break;

    default:
      break;
  }
}

void BleHidServer::updateStatusCharacteristicValue() {
  if (!_charHostStatus) return;
  HostStatusPacket pkt{};
  pkt.op = OP_HOST_STATUS;
  pkt.usbMounted = (_hid && _hid->isUsbMounted()) ? 1 : 0;
  pkt.usbSuspended = (_hid && _hid->isUsbSuspended()) ? 1 : 0;
  pkt.kbLeds = _hid ? _hid->keyboardLeds() : 0;
  pkt.linkEncrypted = _encrypted ? 1 : 0;
  pkt.usbProfile = _hid ? static_cast<uint8_t>(_hid->usbProfile()) : 0;
  pkt.capabilities = kHostCapKbRepeatTap;
  _charHostStatus->setValue(reinterpret_cast<uint8_t*>(&pkt), sizeof(pkt));
}

void BleHidServer::notifyHostStatus() {
  updateStatusCharacteristicValue();
  if (_charHostStatus && _connected) {
    _charHostStatus->notify();
  }
}

void BleHidServer::clearAllBonds() {
  if (_connected && _server && _connHandle != BLE_HS_CONN_HANDLE_NONE) {
    _server->disconnect(_connHandle);
  }
  ble_store_clear();
  if (_hid) {
    _hid->enqueuePanicRelease();
  }
  BLEDevice::startAdvertising();
}

}  // namespace hidbridge
