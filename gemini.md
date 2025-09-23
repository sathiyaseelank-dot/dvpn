# Project Plan & Next Steps

This file tracks the high-level goals and immediate next actions for our collaboration on the Android VPN project.

### High-Level Goals for Full Functionality

Based on the latest updates, the following components are needed to complete the application:

1.  **[COMPLETED] Provide `go-tun2socks` AAR:** The AAR is built from the `go-mobile/` module. The Go code is compiled into the AAR via `gomobile` and accessed from the Android app using JNI.
2.  **[COMPLETED] Provide `WireGuard-go` AAR:** Create a new AAR that implements the specified WireGuard server API to replace the current stub engine.
3.  **[PENDING] Implement Socket Protection (Optional):** Add `Protect(fd)` plumbing to prevent the SOCKS5 connection from looping back through the VPN.

---

### `WireGuard-go` AAR API Requirement

The `WireGuard-go` AAR must expose the following API, which the app will call via reflection (e.g., from a class named `org.wireguard.server.WireGuardServer`):

*   `Start(String privateKeyBase64, int listenPort, List<Peer> peers, int tunFd) -> boolean`
*   `Stop()`
*   `IsRunning() -> boolean`

---

### Immediate Next Actions

Here is the agreed-upon plan for our next steps:

1.  **[PENDING] Gemini Task:** Implement socket protection by adding `Protect(fd)` plumbing to prevent the SOCKS5 connection from looping back through the VPN.