package unlock

import (
	"context"
	"crypto/tls"
	"fmt"
	"net"
	"net/http"
	"time"

	"github.com/metacubex/mihomo/component/proxydialer"
	"github.com/metacubex/mihomo/listener/inner"
	mihomoTunnel "github.com/metacubex/mihomo/tunnel"
)

const (
	browserUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
	maxResponseBytes = 2 * 1024 * 1024
)

// probeClients 封装检测使用的 HTTP 客户端（正常跟随重定向与不跟随重定向两个视图，共享同一底层 Transport）。
type probeClients struct {
	transport  *http.Transport
	client     *http.Client
	noRedirect *http.Client
}

func (p *probeClients) close() {
	if p != nil && p.transport != nil {
		p.transport.CloseIdleConnections()
	}
}

// headerRoundTripper 为探测请求补齐常见桌面浏览器请求头，降低基础反爬误判概率。
type headerRoundTripper struct {
	base http.RoundTripper
}

func (h *headerRoundTripper) RoundTrip(req *http.Request) (*http.Response, error) {
	cloned := req.Clone(req.Context())
	if cloned.Header.Get("User-Agent") == "" {
		cloned.Header.Set("User-Agent", browserUserAgent)
	}
	if cloned.Header.Get("Accept-Language") == "" {
		cloned.Header.Set("Accept-Language", "en-US,en;q=0.9")
	}
	if cloned.Header.Get("Accept") == "" {
		cloned.Header.Set("Accept", "*/*")
	}
	return h.base.RoundTrip(cloned)
}

// newProbeClients 根据测试目标构造 HTTP 客户端：
// - proxyName 为空时，通过 Mihomo inner 通道走当前运行模式与分流规则（Direct / Global / Rule）；
// - proxyName 非空时，直接获取对应节点或代理组并通过 proxydialer 拨号（不污染用户连接统计）。
func newProbeClients(proxyName string) (*probeClients, error) {
	var dialFn func(ctx context.Context, network, addr string) (net.Conn, error)

	if proxyName == "" {
		dialFn = func(ctx context.Context, network, addr string) (net.Conn, error) {
			if err := ctx.Err(); err != nil {
				return nil, err
			}
			conn, err := inner.HandleTcp(mihomoTunnel.Tunnel, addr, "")
			if err != nil {
				return nil, err
			}
			return conn, nil
		}
	} else {
		proxy := mihomoTunnel.Proxies()[proxyName]
		if proxy == nil {
			return nil, fmt.Errorf("proxy not found: %s", proxyName)
		}
		d := proxydialer.New(proxy, false)
		dialFn = d.DialContext
	}

	transport := &http.Transport{
		DialContext:           dialFn,
		DisableKeepAlives:     true,
		ForceAttemptHTTP2:     true,
		TLSHandshakeTimeout:   10 * time.Second,
		ResponseHeaderTimeout: 12 * time.Second,
		TLSClientConfig: &tls.Config{
			MinVersion: tls.VersionTLS12,
		},
	}

	rt := &headerRoundTripper{base: transport}

	return &probeClients{
		transport: transport,
		client: &http.Client{
			Transport: rt,
		},
		noRedirect: &http.Client{
			Transport: rt,
			CheckRedirect: func(req *http.Request, via []*http.Request) error {
				return http.ErrUseLastResponse
			},
		},
	}, nil
}
