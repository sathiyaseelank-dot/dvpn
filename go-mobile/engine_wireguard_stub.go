//go:build android && !got2socks

package gotun2socks

func newWireGuardEngine() wireGuardEngine { return &stubWG{} }

type stubWG struct {
	running bool
}

func (w *stubWG) Start(privateKey string, listenPort int, peers []WGPeer, tunFd int) bool {
	w.running = true
	return true
}
func (w *stubWG) Stop()           { w.running = false }
func (w *stubWG) IsRunning() bool { return w.running }
