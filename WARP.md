# WARP.md

This file provides guidance to WARP (warp.dev) when working with code in this repository.

Project overview
- Stack: Android app (Kotlin, Gradle), single module :app, minSdk 24, target/compileSdk 34. Foreground VpnService with a native JNI bridge to tun2socks and optional Go-based backends (gomobile AAR). Compose libs are present for theme, but UI screens use XML.
- Key components:
  - UI: MainActivity (XML layout) toggles the VPN, shows status, and opens SettingsActivity.
  - Service: MyVpnService (android.net.VpnService) runs as a foreground service and orchestrates an embedded SOCKS server and a tun2socks backend. NOTE: As of now, it does not establish a TUN interface; it uses a placeholder tunFd=1 — see “Current gaps” below.
  - Native bridge: Tun2SocksController (JNI) + app/src/main/cpp/tun2socks_jni.cpp expose start/stop/isRunning. CMake-based externalNativeBuild is configured.
  - Tun backends: tun/ has Tun2SocksBackend interface with JniTun2SocksBackend and GoTun2SocksBackend implementations. The Go backend is currently a placeholder pending a real AAR.
  - WireGuard: wg/ contains a WireGuardServerEngine interface and a StubWireGuardServerEngine. WireGuard integration in the service is not wired yet.
- Data/Control flow (current behavior):
  1) MainActivity requests VPN permission via VpnService.prepare().
  2) Activity starts MyVpnService with ACTION_START/ACTION_STOP.
  3) Service starts an Embedded SOCKS server (loopback), then attempts to start tun2socks. The TUN FD is currently a placeholder (1), so packet forwarding is not functional yet.
  4) Service enters foreground with a persistent notification and broadcasts a status intent.

Userspace VPN-server bridge architecture (WireGuard-go + TUN + tun2socks + SOCKS5)
- Client App -> WireGuard Client: Send TCP/UDP request (e.g., HTTPS)
- WireGuard Client -> WireGuard-go (Android app): Encrypted UDP packet arrives
- WireGuard-go -> TUN: Decrypt to raw IP packet and write into TUN
- TUN -> Packet parser / tun2socks: Read raw packet and handle L3/L4 parsing
- Parser -> SOCKS5 Server (remote or embedded): Issue CONNECT dstIP:dstPort
- SOCKS5 -> Internet: Open socket to destination and relay data
- Internet -> SOCKS5: Response data
- SOCKS5 -> Parser: Relay data back
- Parser -> TUN: Wrap back into IP packet and write to TUN
- TUN -> WireGuard-go: Provide packet to WG for transmission
- WireGuard-go -> WireGuard Client: Encrypt and send over UDP
- WireGuard Client -> Client App: Decrypt; app receives response

Notes for this architecture:
- No kernel NAT (no root). All forwarding happens in userspace via SOCKS5.
- This repo contains scaffolding for VpnService, tun2socks (JNI/Go), and a WireGuard server stub. To realize this flow, wire a real userspace WireGuard component to feed/consume the VpnService TUN and bridge it through tun2socks to a SOCKS5 endpoint.

Repository structure (high-level)
- app/: Android application module (Gradle: app/build.gradle.kts)
  - src/main/java/com/example/wireguardsocksvpn/
    - MainActivity, SettingsActivity, Prefs
    - VpnService.kt (class MyVpnService – the foreground VPN service)
    - Tun2SocksController (JNI facade)
    - tun/: Tun2SocksBackend, JniTun2SocksBackend, GoTun2SocksBackend (placeholder)
    - socks/: EmbeddedSocksServer (skeleton SOCKS5)
    - wg/: WireGuardServerEngine, StubWireGuardServerEngine
  - src/main/cpp/: tun2socks_jni.cpp and CMakeLists.txt (native build)
  - src/main/res/: XML layouts (activity_main.xml, activity_settings.xml)
  - tests: src/test and src/androidTest scaffolding
- Top-level Gradle: settings.gradle.kts, build.gradle.kts, gradle.properties, gradle wrapper
- go-mobile/: gomobile-bindable Go module exposing Tun2Socks and a WireGuard server stub

Commands (use the Gradle wrapper)
- Bootstrap/verify
  - List tasks: ./gradlew --no-daemon --no-parallel tasks
  - Clean: ./gradlew --no-daemon clean
- Build
  - Debug APK: ./gradlew --no-daemon :app:assembleDebug
  - Release APK: ./gradlew --no-daemon :app:assembleRelease
- Install/debug on a device/emulator
  - Install debug: ./gradlew --no-daemon :app:installDebug
  - Start the app manually from the launcher; the service runs in foreground when started from the UI.
- Lint/static checks (Android Lint)
  - Lint all variants: ./gradlew --no-daemon :app:lint
  - Lint debug only: ./gradlew --no-daemon :app:lintDebug
- Tests
  - JVM unit tests (host): ./gradlew --no-daemon :app:testDebugUnitTest
  - Instrumented tests (device/emulator required):
    - All: ./gradlew --no-daemon :app:connectedAndroidTest
    - Debug variant only: ./gradlew --no-daemon :app:connectedDebugAndroidTest
- Run a single unit test
  - ./gradlew --no-daemon :app:testDebugUnitTest --tests "com.example.wireguardsocksvpn.ExampleUnitTest.addition_isCorrect"
- Run a single instrumented test (device/emulator required)
  - ./gradlew --no-daemon :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.wireguardsocksvpn.ExampleInstrumentedTest#useAppContext

Native build status
- externalNativeBuild is configured (CMake) at app/src/main/cpp/CMakeLists.txt. The JNI code is in app/src/main/cpp/tun2socks_jni.cpp.
- The CMake script has an option HAVE_TUN2SOCKS (currently ON) and an example add_subdirectory(../../../../outline-go-tun2socks/...). If that path is not present, either:
  - Provide the dependency at the expected path and keep HAVE_TUN2SOCKS=ON, or
  - Turn it OFF and rely on the stub functions, e.g. by adding a CMake definition in Gradle: android.externalNativeBuild.cmake.arguments += listOf("-DHAVE_TUN2SOCKS=OFF").

Notes and caveats (current gaps/mismatches)
- TUN setup missing: MyVpnService doesn’t call VpnService.Builder to establish a TUN and doesn’t detach the interface FD. It uses tunFd=1 as a placeholder. Implement the Builder flow and pass a real fd to tun2socks.
- JNI method names: Kotlin declares nativeStart/nativeStop/nativeIsRunning, but the C++ exports are startTun2Socks/stopTun2Socks/isRunning. Align the names or add JNI wrappers so the symbols resolve at runtime.
- Go backend placeholder: GoTun2SocksBackend references gotun2socks.Gotun2socks.start(...). The actual gomobile package in go-mobile exposes class org.gotun2socks.Tun2Socks with Start/Stop/IsRunning/SetCallback. Update the Kotlin backend to match the AAR’s API once provided.
- Broadcast extras: MainActivity looks for "wireguard_status", but MyVpnService doesn’t include it in the status intent (only "connected" and "tun2socks_status"). Add the extra for consistency.
- Compose vs XML: Compose libs are included for theme previews; screens are XML. That’s fine; no refactor required.

What agents should know
- The primary development loop is Android/Gradle-based. Use the Gradle wrapper in this repo (./gradlew) for all tasks. Avoid IDE-only tasks.
- Foreground service/notification is mandatory for Android VPN services; real VPN flow requires a device/emulator with VPN permission.
- JVM unit tests won’t exercise Android framework or JNI. Instrumented tests are needed for VpnService or native paths.
- Security/permissions: The app declares INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE; the service requires android.permission.BIND_VPN_SERVICE.

Go mobile AAR (go-tun2socks + WireGuard server stub)
- Location: go-mobile/
  - go.mod: Go module for gomobile bind (currently requires go-tun2socks indirectly and gomobile tooling).
  - api.go: Public API (Tun2Socks and WireGuardServer) with both static-style helpers and instance-style methods.
  - engine_stub.go: Default stub implementations (build without external deps).
  - engine_wireguard_stub.go: Stubbed WireGuard server engine for non-got2socks builds.
  - engine_gotun2socks.go: Real go-tun2socks integration behind the build tag got2socks.

Build AAR (stub only, no external deps)
- Prereqs: Go >= 1.22 (module currently declares go 1.22), install gomobile and run gomobile init; Android SDK/NDK available in env
- Command:
  - gomobile bind -target=android -androidapi 24 -javapkg org.gotun2socks -o gotun2socks.aar ./go-mobile

Build AAR with go-tun2socks integration
- Ensure go-mobile/go.mod includes github.com/eycorsican/go-tun2socks
- Build with tag:
  - gomobile bind -target=android -androidapi 24 -tags got2socks -javapkg org.gotun2socks -o gotun2socks.aar ./go-mobile

Expected AAR APIs (used by the app)
- Class org.gotun2socks.Tun2Socks
  - static: int Start(int tunFd, String socksHost, int socksPort, boolean enableUdp, String dnsCsv)
  - static: void Stop()
  - static: boolean IsRunning()
  - static (optional): void SetCallback(Object cb) with methods onTun2SocksStarted(), onTun2SocksStopped(), onTun2SocksError(String)
  - Instance methods with the same signatures also supported by gomobile
- Optional WireGuard server class (same AAR or separate later):
  - boolean Start(String privateKeyBase64, int listenPort, List<Peer>, int tunFd)
  - void Stop()
  - boolean IsRunning()

Android app wiring status (as of now)
- Embedded SOCKS5 server: Skeleton exists (accepts connections, handler is a placeholder).
- VpnService: Starts the SOCKS server and then tun2socks; uses a placeholder TUN fd (1). No VpnService.Builder yet.
- tun2socks backend: JNI backend is wired via Tun2SocksController; Go backend is a placeholder until a real AAR is included (place the AAR under app/libs and Gradle will pick it up via flatDir).
- Settings: UI exposes SOCKS port and WireGuard server fields (stored in SharedPreferences) to prepare for future integration.

What remains to implement
- Establish TUN interface with VpnService.Builder, detach the fd, and pass the real fd to tun2socks.
- Align JNI method names between Kotlin and C++ or add JNI wrappers; optionally hook native callbacks via a setJniCallback method if desired.
- Provide the go-tun2socks AAR (see commands above) and update GoTun2SocksBackend to call org.gotun2socks.Tun2Socks APIs.
- WireGuard server integration: replace stubs with real implementation (AAR via gomobile or Android-compatible WG backend). Decide ownership of the TUN and arrange data path (WG <-> TUN <-> tun2socks).
- Optional: implement VpnService.protect(fd) plumbing to keep backend sockets from looping into the VPN.

Commands summary additions
- Build Android app: ./gradlew --no-daemon :app:assembleDebug
- Build gomobile AAR (stub): gomobile bind -target=android -androidapi 24 -javapkg org.gotun2socks -o gotun2socks.aar ./go-mobile
- Build gomobile AAR (with go-tun2socks): gomobile bind -target=android -androidapi 24 -tags got2socks -javapkg org.gotun2socks -o gotun2socks.aar ./go-mobile
- Use a local AAR: place gotun2socks.aar under app/libs/ (already configured via flatDir) and rebuild.

Rules files
- gemini.md exists.
- No CLAUDE.md, Cursor rules (.cursor/ or .cursorrules), or Copilot instructions (.github/copilot-instructions.md) were found at the time of writing.
