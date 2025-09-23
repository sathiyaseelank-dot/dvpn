package wireguard

import (
	"golang.zx2c4.com/wireguard/conn"
	"golang.zx2c4.com/wireguard/device"
	"net"
	"syscall"
)

// protectedBind is a custom conn.Bind that protects the underlying socket.
type protectedBind struct {
	protector Protector
}

func (b *protectedBind) Open(port uint16) ([]conn.ReceiveFunc, uint16, error) {
	var err error
	var fds [2]int
	var conns [2]net.PacketConn

	// Create IPv4 and IPv6 sockets
	fds[0], err = syscall.Socket(syscall.AF_INET, syscall.SOCK_DGRAM, 0)
	if err != nil {
		return nil, 0, err
	}
	if !b.protector.Protect(fds[0]) {
		return nil, 0, &net.OpError{Op: "protect", Net: "udp", Err: syscall.EINVAL}
	}

	fds[1], err = syscall.Socket(syscall.AF_INET6, syscall.SOCK_DGRAM, 0)
	if err != nil {
		syscall.Close(fds[0])
		return nil, 0, err
	}
	if !b.protector.Protect(fds[1]) {
		syscall.Close(fds[0])
		syscall.Close(fds[1])
		return nil, 0, &net.OpError{Op: "protect", Net: "udp", Err: syscall.EINVAL}
	}

	// Bind sockets
	ipv4Addr := &syscall.SockaddrInet4{Port: int(port)}
	ipv6Addr := &syscall.SockaddrInet6{Port: int(port)}

	err = syscall.Bind(fds[0], ipv4Addr)
	if err != nil {
		syscall.Close(fds[0])
		syscall.Close(fds[1])
		return nil, 0, err
	}
	err = syscall.Bind(fds[1], ipv6Addr)
	if err != nil {
		syscall.Close(fds[0])
		syscall.Close(fds[1])
		return nil, 0, err
	}

	// Convert fds to net.PacketConn
	file4 := syscall.NewFile(uintptr(fds[0]), "v4")
	file6 := syscall.NewFile(uintptr(fds[1]), "v6")
	conns[0], err = net.FilePacketConn(file4)
	if err != nil {
		syscall.Close(fds[0])
		syscall.Close(fds[1])
		return nil, 0, err
	}
	conns[1], err = net.FilePacketConn(file6)
	if err != nil {
		conns[0].Close()
		syscall.Close(fds[1])
		return nil, 0, err
	}

	// Get the port
	localAddr, err := net.ResolveUDPAddr("udp", conns[0].LocalAddr().String())
	if err != nil {
		conns[0].Close()
		conns[1].Close()
		return nil, 0, err
	}

	// Create receive functions
	recvFns := []conn.ReceiveFunc{
		device.NewReceiveFunc(conns[0]),
		device.NewReceiveFunc(conns[1]),
	}

	return recvFns, uint16(localAddr.Port), nil
}

func (b *protectedBind) Close() error {
	return nil
}
