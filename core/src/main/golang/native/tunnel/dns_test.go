package tunnel

import (
	"context"
	"errors"
	"net"
	"net/netip"
	"strings"
	"testing"
	"time"

	"github.com/miekg/dns"
)

type stubResolver struct {
	exchange func(ctx context.Context, m *dns.Msg) (*dns.Msg, error)
}

func (s *stubResolver) LookupIP(context.Context, string) ([]netip.Addr, error)   { return nil, nil }
func (s *stubResolver) LookupIPv4(context.Context, string) ([]netip.Addr, error) { return nil, nil }
func (s *stubResolver) LookupIPv6(context.Context, string) ([]netip.Addr, error) { return nil, nil }
func (s *stubResolver) ResolveECH(context.Context, string) ([]byte, error)       { return nil, nil }
func (s *stubResolver) Invalid() bool                                            { return true }
func (s *stubResolver) ClearCache()                                              {}
func (s *stubResolver) ResetConnection()                                         {}
func (s *stubResolver) ExchangeContext(ctx context.Context, m *dns.Msg) (*dns.Msg, error) {
	return s.exchange(ctx, m)
}

func TestParseDNSQueryType(t *testing.T) {
	valid := map[string]struct {
		wantName string
		wantType uint16
	}{
		"":         {"A", dns.TypeA},
		"  ":       {"A", dns.TypeA},
		"a":        {"A", dns.TypeA},
		"aaaa":     {"AAAA", dns.TypeAAAA},
		"CNAME":    {"CNAME", dns.TypeCNAME},
		"https":    {"HTTPS", dns.TypeHTTPS},
		"txt":      {"TXT", dns.TypeTXT},
		"mx":       {"MX", dns.TypeMX},
	}

	for input, tc := range valid {
		name, qType, err := parseDNSQueryType(input)
		if err != nil {
			t.Fatalf("parseDNSQueryType(%q) unexpected error: %v", input, err)
		}
		if name != tc.wantName || qType != tc.wantType {
			t.Fatalf("parseDNSQueryType(%q) = (%q, %d), want (%q, %d)", input, name, qType, tc.wantName, tc.wantType)
		}
	}

	for _, invalid := range []string{"INVALID", "FOOBAR", "NONE"} {
		if _, _, err := parseDNSQueryType(invalid); err == nil {
			t.Fatalf("parseDNSQueryType(%q) expected error, got nil", invalid)
		}
	}
}

func TestQueryDNSWithResolverFallbacksAndAnswers(t *testing.T) {
	t.Run("空域名返回错误", func(t *testing.T) {
		res := queryDNSWithResolver(nil, "   ", "A", time.Second)
		if res.Status != -1 || res.Error == "" || res.Answers == nil {
			t.Fatalf("unexpected result for empty domain: %+v", res)
		}
	})

	t.Run("不支持的记录类型返回错误", func(t *testing.T) {
		res := queryDNSWithResolver(nil, "example.com", "BADTYPE", time.Second)
		if res.Status != -1 || !strings.Contains(res.Error, "unsupported query type") {
			t.Fatalf("unexpected result for invalid type: %+v", res)
		}
	})

	t.Run("Resolver 为 nil 安全返回错误不 panic", func(t *testing.T) {
		res := queryDNSWithResolver(nil, "example.com", "A", time.Second)
		if res.Status != -1 || !strings.Contains(res.Error, "not active") {
			t.Fatalf("unexpected result for nil resolver: %+v", res)
		}
	})

	t.Run("上游解析出错安全封装", func(t *testing.T) {
		r := &stubResolver{
			exchange: func(context.Context, *dns.Msg) (*dns.Msg, error) {
				return nil, errors.New("i/o timeout")
			},
		}
		res := queryDNSWithResolver(r, "example.com", "AAAA", time.Second)
		if res.Status != -1 || !strings.Contains(res.Error, "i/o timeout") {
			t.Fatalf("unexpected result for resolver error: %+v", res)
		}
	})

	t.Run("正常解析 A 与 CNAME 记录", func(t *testing.T) {
		r := &stubResolver{
			exchange: func(_ context.Context, m *dns.Msg) (*dns.Msg, error) {
				resp := new(dns.Msg)
				resp.SetReply(m)
				resp.Rcode = dns.RcodeSuccess
				resp.Answer = []dns.RR{
					&dns.CNAME{
						Hdr:    dns.RR_Header{Name: "www.example.com.", Rrtype: dns.TypeCNAME, Class: dns.ClassINET, Ttl: 300},
						Target: "example.com.",
					},
					&dns.A{
						Hdr: dns.RR_Header{Name: "example.com.", Rrtype: dns.TypeA, Class: dns.ClassINET, Ttl: 120},
						A:   net.ParseIP("93.184.216.34"),
					},
				}
				return resp, nil
			},
		}

		res := queryDNSWithResolver(r, "www.example.com", "a", time.Second)
		if res.Error != "" || res.Status != dns.RcodeSuccess || res.QueryType != "A" {
			t.Fatalf("unexpected success result: %+v", res)
		}
		if len(res.Answers) != 2 {
			t.Fatalf("len(Answers) = %d, want 2", len(res.Answers))
		}
		if res.Answers[0].Type != "CNAME" || res.Answers[0].TTL != 300 || res.Answers[0].Data != "example.com." {
			t.Errorf("unexpected answer[0]: %+v", res.Answers[0])
		}
		if res.Answers[1].Type != "A" || res.Answers[1].TTL != 120 || res.Answers[1].Data != "93.184.216.34" {
			t.Errorf("unexpected answer[1]: %+v", res.Answers[1])
		}
	})

	t.Run("NXDOMAIN 返回正确状态码与空记录", func(t *testing.T) {
		r := &stubResolver{
			exchange: func(_ context.Context, m *dns.Msg) (*dns.Msg, error) {
				resp := new(dns.Msg)
				resp.SetReply(m)
				resp.Rcode = dns.RcodeNameError
				return resp, nil
			},
		}

		res := queryDNSWithResolver(r, "nonexistent.example", "A", time.Second)
		if res.Error != "" || res.Status != dns.RcodeNameError || len(res.Answers) != 0 {
			t.Fatalf("unexpected NXDOMAIN result: %+v", res)
		}
	})
}

func TestCacheCleanupNilSafety(t *testing.T) {
	if !FlushFakeIP() {
		t.Fatal("FlushFakeIP with nil DefaultHostMapper should safely return true")
	}
	// ClearDnsCache 在未初始化 SystemResolver/DefaultResolver 时不应 panic
	ClearDnsCache()
}
