package config

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"mime"
	"net/http"
	U "net/url"
	"os"
	P "path"
	"path/filepath"
	"regexp"
	"runtime"
	"strconv"
	"strings"
	"time"

	"cfa/native/app"

	"github.com/metacubex/mihomo/adapter/provider"
	clashHttp "github.com/metacubex/mihomo/component/http"
	RB "github.com/metacubex/mihomo/rules/bundle"
)

type Status struct {
	Action            string   `json:"action"`
	Args              []string `json:"args"`
	Progress          int      `json:"progress"`
	MaxProgress       int      `json:"max"`
	SubUpload         *int64   `json:"subUpload,omitempty"`
	SubDownload       *int64   `json:"subDownload,omitempty"`
	SubTotal          *int64   `json:"subTotal,omitempty"`
	SubExpire         *int64   `json:"subExpire,omitempty"`
	SubUpdateInterval *int64   `json:"subUpdateInterval,omitempty"`
	SubName           *string  `json:"subName,omitempty"`
}

type fetchHeader struct {
	SubscriptionUserInfo  string
	ProfileUpdateInterval string
	ProfileTitle          string
	ContentDisposition    string
}

var (
	// 匹配错误消息中的 URL（支持 IPv6 方括号，排除空白与常见包裹符号）
	urlInTextPattern = regexp.MustCompile(`[a-zA-Z][a-zA-Z0-9+.-]*://[^\s"'<>(){}]+`)
	// 匹配标准 X25519 与混合抗量子（PQ）Age 私钥，避免敏感密钥通过错误文案外泄
	ageSecretKeyPattern = regexp.MustCompile(`(?i)AGE-SECRET-KEY-[A-Z0-9]+(?:-[A-Z0-9]+)*`)
)

// sanitizeQueryString 对 URL 查询参数脱敏：保留参数名并遮罩值，无等号的裸参数整体遮罩。
func sanitizeQueryString(rawQuery string) string {
	if rawQuery == "" {
		return ""
	}

	parts := strings.Split(rawQuery, "&")
	for i, part := range parts {
		if part == "" {
			continue
		}
		key, _, hasEq := strings.Cut(part, "=")
		if hasEq {
			parts[i] = key + "=***"
		} else {
			parts[i] = "***"
		}
	}
	return strings.Join(parts, "&")
}

// sanitizeURLString 对单个 URL 字符串脱敏：保留 scheme/host/path，隐藏 userinfo、query 参数值与 fragment。
func sanitizeURLString(raw string) string {
	schemeSep := strings.Index(raw, "://")
	if schemeSep <= 0 {
		return raw
	}

	scheme := raw[:schemeSep]
	rest := raw[schemeSep+3:]

	// 剥离 fragment，防止自定义备注或片段携带敏感凭据
	if hashIdx := strings.IndexByte(rest, '#'); hashIdx >= 0 {
		rest = rest[:hashIdx]
	}

	beforeQuery, rawQuery, hasQuery := strings.Cut(rest, "?")

	authority := beforeQuery
	path := ""
	if slashIdx := strings.IndexByte(beforeQuery, '/'); slashIdx >= 0 {
		authority = beforeQuery[:slashIdx]
		path = beforeQuery[slashIdx:]
	}

	// 使用 LastIndexByte 兼容密码中包含 @ 符号的情况，统一遮罩 userinfo
	if atIdx := strings.LastIndexByte(authority, '@'); atIdx >= 0 {
		host := authority[atIdx+1:]
		if atIdx > 0 {
			authority = "***@" + host
		} else {
			authority = host
		}
	}

	var builder strings.Builder
	builder.WriteString(scheme)
	builder.WriteString("://")
	builder.WriteString(authority)
	builder.WriteString(path)
	if hasQuery {
		builder.WriteByte('?')
		builder.WriteString(sanitizeQueryString(rawQuery))
	}
	return builder.String()
}

// sanitizeURL 对已解析的 URL 对象做脱敏处理。
func sanitizeURL(u *U.URL) string {
	if u == nil {
		return ""
	}

	if u.Opaque != "" {
		res := u.Scheme + ":" + u.Opaque
		if u.RawQuery != "" {
			res += "?" + sanitizeQueryString(u.RawQuery)
		}
		return ageSecretKeyPattern.ReplaceAllString(res, "AGE-SECRET-KEY-***")
	}

	return ageSecretKeyPattern.ReplaceAllString(sanitizeURLString(u.String()), "AGE-SECRET-KEY-***")
}

// sanitizeErrorText 对错误文本中的 URL 敏感信息及 Age 私钥做脱敏。
func sanitizeErrorText(text string) string {
	if text == "" {
		return ""
	}

	redacted := urlInTextPattern.ReplaceAllStringFunc(text, func(matched string) string {
		trimmed := matched
		// 保留紧跟在裸 URL 后的分隔标点，以及非 IPv6 配对的末尾右方括号
		for len(trimmed) > 0 {
			last := trimmed[len(trimmed)-1]
			if last == ':' || last == ',' || last == ';' {
				trimmed = trimmed[:len(trimmed)-1]
				continue
			}
			if last == ']' && strings.Count(trimmed, "[") < strings.Count(trimmed, "]") {
				trimmed = trimmed[:len(trimmed)-1]
				continue
			}
			break
		}
		suffix := matched[len(trimmed):]
		return sanitizeURLString(trimmed) + suffix
	})

	return ageSecretKeyPattern.ReplaceAllString(redacted, "AGE-SECRET-KEY-***")
}

// sanitizeError 返回脱敏后的错误；若错误文案无敏感内容则保持原错误不变。
func sanitizeError(err error) error {
	if err == nil {
		return nil
	}

	original := err.Error()
	redacted := sanitizeErrorText(original)
	if redacted == original {
		return err
	}

	return errors.New(redacted)
}

// normalizeSubscriptionExpire 将订阅到期时间统一换算为毫秒级时间戳。
// 秒级时间戳（< 1_000_000_000_000）乘以 1000；若机场已返回毫秒级时间戳则直接保留，防止溢出。
func normalizeSubscriptionExpire(raw int64) int64 {
	if raw <= 0 {
		return 0
	}
	if raw >= 1_000_000_000_000 {
		return raw
	}
	return raw * 1000
}

func openUrl(ctx context.Context, url string) (io.ReadCloser, fetchHeader, error) {
	response, err := clashHttp.HttpRequest(ctx, url, http.MethodGet, http.Header{"User-Agent": {"ClashMetaForAndroid/" + app.VersionName()}}, nil)

	if err != nil {
		return nil, fetchHeader{}, err
	}

	return response.Body, fetchHeader{
		SubscriptionUserInfo:  response.Header.Get("subscription-userinfo"),
		ProfileUpdateInterval: response.Header.Get("profile-update-interval"),
		ProfileTitle:          response.Header.Get("profile-title"),
		ContentDisposition:    response.Header.Get("content-disposition"),
	}, nil
}

func openContent(url string) (io.ReadCloser, error) {
	return app.OpenContent(url)
}

func fetch(url *U.URL, file string) (fetchHeader, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	defer cancel()

	var reader io.ReadCloser
	var header fetchHeader
	var err error

	switch url.Scheme {
	case "http", "https":
		reader, header, err = openUrl(ctx, url.String())
	case "content":
		reader, err = openContent(url.String())
	default:
		err = fmt.Errorf("unsupported scheme %s of %s", url.Scheme, sanitizeURL(url))
	}

	if err != nil {
		return fetchHeader{}, sanitizeError(err)
	}

	defer reader.Close()

	if err := writeFile(file, reader); err != nil {
		return fetchHeader{}, sanitizeError(err)
	}

	return header, nil
}

func writeFile(file string, reader io.Reader) error {
	_ = os.MkdirAll(P.Dir(file), 0700)

	f, err := os.OpenFile(file, os.O_WRONLY|os.O_TRUNC|os.O_CREATE, 0600)
	if err != nil {
		return err
	}

	defer f.Close()

	_, err = io.Copy(f, reader)
	if err != nil {
		_ = os.Remove(file)
	}

	return err
}

func parseProfileUpdateInterval(value string) (int64, bool) {
	hours, err := strconv.ParseInt(strings.TrimSpace(value), 10, 64)
	if err != nil {
		return 0, false
	}

	if hours <= 0 {
		return 0, true
	}

	interval := time.Duration(hours) * time.Hour
	if interval < 15*time.Minute {
		interval = 15 * time.Minute
	}

	return int64(interval / time.Millisecond), true
}

// sanitizeSubscriptionName 清理订阅名称中的空白与换行，并限制最大长度
func sanitizeSubscriptionName(raw string) string {
	cleaned := strings.TrimSpace(raw)
	cleaned = strings.ReplaceAll(cleaned, "\r", " ")
	cleaned = strings.ReplaceAll(cleaned, "\n", " ")
	cleaned = strings.TrimSpace(cleaned)
	if cleaned == "" {
		return ""
	}

	runes := []rune(cleaned)
	if len(runes) > 100 {
		return strings.TrimSpace(string(runes[:100]))
	}
	return cleaned
}

// decodeProfileTitle 解析 profile-title 响应头（支持 base64: 前缀及 URL 编码）
func decodeProfileTitle(value string) string {
	trimmed := strings.TrimSpace(value)
	if trimmed == "" {
		return ""
	}

	if len(trimmed) >= 7 && strings.EqualFold(trimmed[:7], "base64:") {
		encoded := strings.TrimSpace(trimmed[7:])
		decoded, err := base64.StdEncoding.DecodeString(encoded)
		if err != nil {
			decoded, err = base64.RawStdEncoding.DecodeString(encoded)
		}
		if err == nil {
			return sanitizeSubscriptionName(string(decoded))
		}
	}

	if strings.Contains(trimmed, "%") {
		if unescaped, err := U.QueryUnescape(trimmed); err == nil {
			return sanitizeSubscriptionName(unescaped)
		}
	}

	return sanitizeSubscriptionName(trimmed)
}

// extractNameFromContentDisposition 从 Content-Disposition 响应头提取并清理文件名
func extractNameFromContentDisposition(value string) string {
	if strings.TrimSpace(value) == "" {
		return ""
	}

	_, params, err := mime.ParseMediaType(value)
	if err != nil {
		return ""
	}

	filename := strings.TrimSpace(params["filename"])
	if filename == "" {
		return ""
	}

	base := filepath.Base(filename)
	ext := filepath.Ext(base)
	switch strings.ToLower(ext) {
	case ".yaml", ".yml", ".txt", ".conf", ".json":
		base = strings.TrimSuffix(base, ext)
	}

	name := sanitizeSubscriptionName(base)
	switch strings.ToLower(name) {
	case "", "config", "clash", "profile", "sub", "subscription", "download":
		return ""
	default:
		return name
	}
}

// extractSubscriptionName 按优先级从响应头与订阅 URL 中提取机场名称
func extractSubscriptionName(header fetchHeader, rawURL *U.URL) string {
	if name := decodeProfileTitle(header.ProfileTitle); name != "" {
		return name
	}

	if name := extractNameFromContentDisposition(header.ContentDisposition); name != "" {
		return name
	}

	if rawURL != nil {
		if name := sanitizeSubscriptionName(rawURL.Fragment); name != "" {
			return name
		}
		query := rawURL.Query()
		for _, key := range []string{"remarks", "remark", "name", "title"} {
			if name := sanitizeSubscriptionName(query.Get(key)); name != "" {
				return name
			}
		}
	}

	return ""
}

func reportSubscriptionInfo(header fetchHeader, rawURL *U.URL, reportStatus func(string)) {
	userinfo := header.SubscriptionUserInfo
	updateIntervalHeader := header.ProfileUpdateInterval
	subName := extractSubscriptionName(header, rawURL)
	if userinfo == "" && updateIntervalHeader == "" && subName == "" {
		return
	}

	status := Status{
		Action:      "SubscriptionInfo",
		Args:        []string{},
		Progress:    -1,
		MaxProgress: -1,
	}

	if userinfo != "" {
		info := provider.NewSubscriptionInfo(userinfo)
		expire := normalizeSubscriptionExpire(info.Expire)
		status.SubUpload = &info.Upload
		status.SubDownload = &info.Download
		status.SubTotal = &info.Total
		status.SubExpire = &expire
	}

	if interval, ok := parseProfileUpdateInterval(updateIntervalHeader); ok {
		status.SubUpdateInterval = &interval
	}

	if subName != "" {
		status.SubName = &subName
	}

	bytes, _ := json.Marshal(&status)
	reportStatus(string(bytes))
}

func FetchAndValid(
	path string,
	url string,
	force bool,
	reportStatus func(string),
) error {
	configPath := P.Join(path, "config.yaml")

	if _, err := os.Stat(configPath); os.IsNotExist(err) || force {
		url, err := U.Parse(url)
		if err != nil {
			return sanitizeError(err)
		}

		bytes, _ := json.Marshal(&Status{
			Action:      "FetchConfiguration",
			Args:        []string{url.Host},
			Progress:    -1,
			MaxProgress: -1,
		})

		reportStatus(string(bytes))

		header, err := fetch(url, configPath)
		if err != nil {
			return sanitizeError(err)
		}

		reportSubscriptionInfo(header, url, reportStatus)
	}

	defer runtime.GC()

	rawCfg, err := UnmarshalAndPatch(path)
	if err != nil {
		return sanitizeError(err)
	}

	forEachProviders(rawCfg, func(index int, total int, name string, provider map[string]any, prefix string) {
		bytes, _ := json.Marshal(&Status{
			Action:      "FetchProviders",
			Args:        []string{name},
			Progress:    index,
			MaxProgress: total,
		})

		reportStatus(string(bytes))

		u, uok := provider["url"]
		p, pok := provider["path"]

		if !uok || !pok {
			return
		}

		us, uok := u.(string)
		ps, pok := p.(string)

		if !uok || !pok {
			return
		}

		if _, err := os.Stat(ps); err == nil {
			return
		}

		url, err := U.Parse(us)
		if err != nil {
			return
		}

		if prefix == RULES {
			if pib, uok := provider["path-in-bundle"]; uok {
				if pib, uok := pib.(string); uok && pib != "" {
					// actually, we don't need to extract the file here; the core will do it.
					// however, due to historical reasons, CMFA fetches provider content when loading profile,
					// so we maintain consistency with the old behavior.
					if file, err := RB.Open(pib); err == nil {
						defer file.Close()
						if err := writeFile(ps, file); err == nil {
							return
						}
					}
				}
			}
		}

		_, _ = fetch(url, ps)
	})

	bytes, _ := json.Marshal(&Status{
		Action:      "Verifying",
		Args:        []string{},
		Progress:    0xffff,
		MaxProgress: 0xffff,
	})

	reportStatus(string(bytes))

	cfg, err := Parse(rawCfg)
	if err != nil {
		return sanitizeError(err)
	}

	destroyProviders(cfg)

	return nil
}
