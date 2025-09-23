//go:build android && !got2socks

package gotun2socks

// Default stub implementations (no-op) so the module binds cleanly.

type stubTun2Socks struct {
	running bool
}

func newTun2SocksEngine() tun2socksEngine { return &stubTun2Socks{} }

func (s *stubTun2Socks) Start(tunFd int, host string, port int, enableUDP bool, dnsCsv string, cb Callback) int {
	s.running = true
	if cb != nil {
		cb.OnTun2SocksStarted()
	}
	return 0
}
func (s *stubTun2Socks) Stop() {
	if s.running && cb != nil {
		cb.OnTun2SocksStopped()
	}
	s.running = false
}
func (s *stubTun2Socks) IsRunning() bool { return s.running }
