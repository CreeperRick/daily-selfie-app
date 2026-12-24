// Package tsbridge runs a private Tailscale node inside the app and
// forwards a local port to the server. No VPN and no Tailscale app needed.
package tsbridge

import (
	"context"
	"io"
	"net"
	"os"
	"sync"
	"time"

	"github.com/wlynxg/anet"
	"tailscale.com/net/netmon"
	"tailscale.com/tsnet"
)

var (
	mu    sync.Mutex
	local string
)

func init() {
	// Android 11+ blocks Go's own way of listing network interfaces.
	netmon.RegisterInterfaceGetter(func() ([]netmon.Interface, error) {
		list, err := anet.Interfaces()
		if err != nil {
			return nil, err
		}
		out := make([]netmon.Interface, 0, len(list))
		for i := range list {
			addrs, err := anet.InterfaceAddrsByInterface(&list[i])
			if err != nil {
				continue
			}
			out = append(out, netmon.Interface{Interface: &list[i], AltAddrs: addrs})
		}
		return out, nil
	})
}

// Start joins the tailnet (once) and returns a local address leading to target.
func Start(dir, authKey, hostname, target string) (string, error) {
	mu.Lock()
	defer mu.Unlock()
	if local != "" {
		return local, nil
	}
	os.Setenv("HOME", dir)
	os.Setenv("TS_LOGS_DIR", dir)
	s := &tsnet.Server{Dir: dir, AuthKey: authKey, Hostname: hostname}
	ctx, cancel := context.WithTimeout(context.Background(), 45*time.Second)
	defer cancel()
	if _, err := s.Up(ctx); err != nil {
		s.Close()
		return "", err
	}
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		s.Close()
		return "", err
	}
	go func() {
		for {
			c, err := l.Accept()
			if err != nil {
				return
			}
			go forward(s, c, target)
		}
	}()
	local = l.Addr().String()
	return local, nil
}

func forward(s *tsnet.Server, c net.Conn, target string) {
	defer c.Close()
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	r, err := s.Dial(ctx, "tcp", target)
	if err != nil {
		return
	}
	defer r.Close()
	go func() {
		io.Copy(r, c)
	}()
	io.Copy(c, r)
}
