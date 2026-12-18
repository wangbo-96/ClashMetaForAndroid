package tunnel

import (
	"context"
	"fmt"
	"strings"
	"time"

	"github.com/metacubex/mihomo/component/resolver"
	"github.com/metacubex/mihomo/log"
	"github.com/miekg/dns"
)

const dnsQueryTimeout = 5 * time.Second

// DnsAnswer 表示单条 DNS 响应记录，字段与 Kotlin 层 DnsAnswer 一一对应。
type DnsAnswer struct {
	Name string `json:"name"`
	Type string `json:"type"`
	TTL  int    `json:"ttl"`
	Data string `json:"data"`
}

// DnsQueryResult 表示一次内置 DNS 查询诊断结果，字段与 Kotlin 层 DnsQueryResult 一一对应。
type DnsQueryResult struct {
	Name      string      `json:"name"`
	QueryType string      `json:"queryType"`
	Status    int         `json:"status"`
	ElapsedMs int64       `json:"elapsedMs"`
	Answers   []DnsAnswer `json:"answers"`
	Error     string      `json:"error,omitempty"`
}

// FlushFakeIP 清理内核 FakeIP 映射池；无错误时返回 true。
func FlushFakeIP() bool {
	if err := resolver.FlushFakeIP(); err != nil {
		log.Warnln("Flush FakeIP failed: %s", err.Error())
		return false
	}
	return true
}

// ClearDnsCache 清理内核 DNS 缓存并重置上游 DNS 连接，避免 SystemResolver 为空时发生空指针异常。
func ClearDnsCache() {
	if resolver.SystemResolver != nil {
		resolver.ClearCache()
		resolver.ResetConnection()
		return
	}

	if resolver.DefaultResolver != nil {
		resolver.DefaultResolver.ClearCache()
		resolver.DefaultResolver.ResetConnection()
	}
}

// parseDNSQueryType 校验并解析 DNS 记录类型字符串（默认 A，支持 A/AAAA/CNAME/HTTPS/TXT/MX 等）。
func parseDNSQueryType(recordType string) (string, uint16, error) {
	normalized := strings.ToUpper(strings.TrimSpace(recordType))
	if normalized == "" {
		normalized = "A"
	}

	qType, exist := dns.StringToType[normalized]
	if !exist || qType == dns.TypeNone {
		return normalized, 0, fmt.Errorf("unsupported query type: %s", normalized)
	}

	return normalized, qType, nil
}

// extractDnsAnswer 从 miekg/dns 应答记录提取名称、记录类型名、TTL 与纯数据载荷。
func extractDnsAnswer(rr dns.RR) DnsAnswer {
	header := rr.Header()
	rrType := dns.TypeToString[header.Rrtype]
	if rrType == "" {
		rrType = fmt.Sprintf("TYPE%d", header.Rrtype)
	}

	fullStr := rr.String()
	headerStr := header.String()
	data := fullStr
	if len(fullStr) >= len(headerStr) && strings.HasPrefix(fullStr, headerStr) {
		data = strings.TrimSpace(fullStr[len(headerStr):])
	}

	return DnsAnswer{
		Name: header.Name,
		Type: rrType,
		TTL:  int(header.Ttl),
		Data: data,
	}
}

// queryDNSWithResolver 使用指定 Resolver 执行 DNS 查询，所有异常路径均安全封装为 DnsQueryResult。
func queryDNSWithResolver(r resolver.Resolver, name, recordType string, timeout time.Duration) *DnsQueryResult {
	trimmedName := strings.TrimSpace(name)
	normalizedType, qType, typeErr := parseDNSQueryType(recordType)
	if typeErr != nil {
		return &DnsQueryResult{
			Name:      trimmedName,
			QueryType: normalizedType,
			Status:    -1,
			Answers:   []DnsAnswer{},
			Error:     typeErr.Error(),
		}
	}

	if trimmedName == "" {
		return &DnsQueryResult{
			Name:      trimmedName,
			QueryType: normalizedType,
			Status:    -1,
			Answers:   []DnsAnswer{},
			Error:     "domain name is empty",
		}
	}

	if r == nil {
		return &DnsQueryResult{
			Name:      trimmedName,
			QueryType: normalizedType,
			Status:    -1,
			Answers:   []DnsAnswer{},
			Error:     "DNS resolver is not active",
		}
	}

	start := time.Now()
	ctx, cancel := context.WithTimeout(context.Background(), timeout)
	defer cancel()

	msg := new(dns.Msg)
	msg.SetQuestion(dns.Fqdn(trimmedName), qType)

	resp, err := r.ExchangeContext(ctx, msg)
	elapsedMs := time.Since(start).Milliseconds()
	if err != nil {
		return &DnsQueryResult{
			Name:      trimmedName,
			QueryType: normalizedType,
			Status:    -1,
			ElapsedMs: elapsedMs,
			Answers:   []DnsAnswer{},
			Error:     err.Error(),
		}
	}

	if resp == nil {
		return &DnsQueryResult{
			Name:      trimmedName,
			QueryType: normalizedType,
			Status:    -1,
			ElapsedMs: elapsedMs,
			Answers:   []DnsAnswer{},
			Error:     "empty DNS response",
		}
	}

	answers := make([]DnsAnswer, 0, len(resp.Answer))
	for _, rr := range resp.Answer {
		if rr == nil {
			continue
		}
		answers = append(answers, extractDnsAnswer(rr))
	}

	return &DnsQueryResult{
		Name:      trimmedName,
		QueryType: normalizedType,
		Status:    resp.Rcode,
		ElapsedMs: elapsedMs,
		Answers:   answers,
	}
}

// QueryDNS 通过当前内核默认 DNS 引擎执行 5 秒超时的解析查询。
func QueryDNS(name, recordType string) *DnsQueryResult {
	return queryDNSWithResolver(resolver.DefaultResolver, name, recordType, dnsQueryTimeout)
}
