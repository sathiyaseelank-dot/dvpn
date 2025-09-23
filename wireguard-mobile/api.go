package wireguardmobile

import (
	"encoding/base64"
	"fmt"
	"os"
	"sync"
	"sync/atomic"

	"golang.zx2c4.com/wireguard/device"
	"golang.zx2c4.com/wireguard/ipc"
	"golang.zx2c4.com/wireguard/tun"
)

// WGPeer represents a WireGuard peer configuration.
type WGPeer struct {
	PublicKey           string
	AllowedIPs          []string
	Endpoint            string
	PresharedKey        string
	PersistentKeepalive int
}

// Protector is an interface for protecting a socket file descriptor.
type Protector interface {
	Protect(fd int) bool
}

// Callback is an interface for receiving status updates.
type Callback interface {
	OnStarted()
	OnStopped()
	OnError(msg string)
	OnPeerConnected(publicKey string)
	OnPeerDisconnected(publicKey string)
}

// WireGuardServer is the main struct for managing the WireGuard server.
type WireGuardServer struct {
	device    *device.Device
	protector Protector
	callback  Callback
	isRunning int32
	wg        sync.WaitGroup
}

// NewWireGuardServer creates a new WireGuardServer instance.
func NewWireGuardServer() *WireGuardServer {
	return &WireGuardServer{}
}

// SetProtector sets the socket protector.
func (w *WireGuardServer) SetProtector(p Protector) {
	w.protector = p
}

// SetCallback sets the status callback.
func (w *WireGuardServer) SetCallback(cb Callback) {
	w.callback = cb
}

// Start creates and starts a new WireGuard device.
func (w *WireGuardServer) Start(privateKeyBase64 string, listenPort int, peers []*WGPeer, tunFd int) bool {
	if !atomic.CompareAndSwapInt32(&w.isRunning, 0, 1) {
		w.onError("already running")
		return false
	}

	privateKey, err := base64.StdEncoding.DecodeString(privateKeyBase64)
	if err != nil || len(privateKey) != 32 {
		w.onError("invalid private key")
		return false
	}

	tunDevice, err := tun.CreateTUNFromFD(tunFd)
	if err != nil {
		w.onError(fmt.Sprintf("failed to create TUN from fd: %v", err))
		return false
	}

	w.device = device.NewDevice(tunDevice, &protectedBind{protector: w.protector}, device.NewLogger(device.LogLevelVerbose, "wg-go: "))

	config := w.buildConfig(string(privateKey), listenPort, peers)
	if err := w.device.IpcSet(config); err != nil {
		w.onError(fmt.Sprintf("failed to set IPC config: %v", err))
		return false
	}

	w.device.Up()
	w.onStarted()

	return true
}

// Stop stops the WireGuard device.
func (w *WireGuardServer) Stop() {
	if !atomic.CompareAndSwapInt32(&w.isRunning, 1, 0) {
		return
	}
	if w.device != nil {
		w.device.Close()
		w.device = nil
	}
	w.onStopped()
}

// IsRunning returns true if the device is up.
func (w *WireGuardServer) IsRunning() bool {
	return atomic.LoadInt32(&w.isRunning) == 1
}

func (w *WireGuardServer) buildConfig(privateKey string, listenPort int, peers []*WGPeer) string {
	config := fmt.Sprintf("private_key=%s\nlisten_port=%d\n", privateKey, listenPort)
	for _, p := range peers {
		config += fmt.Sprintf("public_key=%s\n", p.PublicKey)
		if p.PresharedKey != "" {
			config += fmt.Sprintf("preshared_key=%s\n", p.PresharedKey)
		}
		if p.Endpoint != "" {
			config += fmt.Sprintf("endpoint=%s\n", p.Endpoint)
		}
		if p.PersistentKeepalive > 0 {
			config += fmt.Sprintf("persistent_keepalive_interval=%d\n", p.PersistentKeepalive)
		}
		for _, ip := range p.AllowedIPs {
			config += fmt.Sprintf("allowed_ip=%s\n", ip)
		}
	}
	return config
}

// Helper methods for callbacks
func (w *WireGuardServer) onStarted() {
	if w.callback != nil {
		w.callback.OnStarted()
	}
}

func (w *WireGuardServer) onStopped() {
	if w.callback != nil {
		w.callback.OnStopped()
	}
}

func (w *WireGuardServer) onError(msg string) {
	if w.callback != nil {
		w.callback.OnError(msg)
	}
}
