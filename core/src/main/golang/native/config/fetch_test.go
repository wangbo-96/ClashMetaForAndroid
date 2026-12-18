package config

import (
	"encoding/json"
	"errors"
	"net"
	U "net/url"
	"strings"
	"testing"
)

func TestSanitizeErrorText(t *testing.T) {
	cases := []struct {
		name      string
		input     string
		want      string
		forbidden []string
	}{
		{
			name:  "带凭据与查询参数的 HTTPS 请求错误",
			input: `Get "https://alice:s3cr3t@sub.example.com:8443/api/v1/sub?token=tok_abc123&flag=clash": context deadline exceeded`,
			want:  `Get "https://***@sub.example.com:8443/api/v1/sub?token=***&flag=***": context deadline exceeded`,
			forbidden: []string{
				"alice", "s3cr3t", "tok_abc123", "clash",
			},
		},
		{
			name:  "密码中包含 @ 符号",
			input: `Get "https://user:p@ss@word@sub.example.com/sub?key=val123": i/o timeout`,
			want:  `Get "https://***@sub.example.com/sub?key=***": i/o timeout`,
			forbidden: []string{
				"user", "p@ss", "word", "val123",
			},
		},
		{
			name:  "无等号的裸查询令牌与 fragment",
			input: `Get "https://sub.example.com/sub?bareSecretToken#privateNote": EOF`,
			want:  `Get "https://sub.example.com/sub?***": EOF`,
			forbidden: []string{
				"bareSecretToken", "privateNote",
			},
		},
		{
			name:  "单段 userinfo 裸令牌",
			input: `Get "https://only_secret_token@sub.example.com/profile.yaml": 403 Forbidden`,
			want:  `Get "https://***@sub.example.com/profile.yaml": 403 Forbidden`,
			forbidden: []string{
				"only_secret_token",
			},
		},
		{
			name:  "IPv6 主机地址",
			input: `Get "http://[::1]:8080/sub?token=ipv6secret": connection refused`,
			want:  `Get "http://[::1]:8080/sub?token=***": connection refused`,
			forbidden: []string{
				"ipv6secret",
			},
		},
		{
			name:  "裸 URL 后紧跟冒号或右方括号",
			input: `open content://com.example.provider/doc?token=mysecret: [https://sub.example.com/sub?k=v]`,
			want:  `open content://com.example.provider/doc?token=***: [https://sub.example.com/sub?k=***]`,
			forbidden: []string{
				"mysecret", "=v",
			},
		},
		{
			name:  "标准与混合抗量子 Age 私钥",
			input: `decrypt failed with AGE-SECRET-KEY-1QQQQQQQQQQQQQQQQQQQQ and AGE-SECRET-KEY-PQ-1ABCDEFG1234567`,
			want:  `decrypt failed with AGE-SECRET-KEY-*** and AGE-SECRET-KEY-***`,
			forbidden: []string{
				"1QQQQQQQQQQQQQQQQQQQQ", "PQ-1ABCDEFG1234567",
			},
		},
		{
			name:  "无敏感信息的普通错误原样保留",
			input: `yaml: line 12: could not find expected ':'`,
			want:  `yaml: line 12: could not find expected ':'`,
		},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			got := sanitizeErrorText(tc.input)
			if got != tc.want {
				t.Fatalf("sanitizeErrorText() =\n  %q\nwant:\n  %q", got, tc.want)
			}
			for _, secret := range tc.forbidden {
				if strings.Contains(got, secret) {
					t.Errorf("sanitized text leaked %q: %q", secret, got)
				}
			}
		})
	}
}

func TestSanitizeErrorPreservesPlainError(t *testing.T) {
	if sanitizeError(nil) != nil {
		t.Fatal("sanitizeError(nil) should return nil")
	}

	plain := errors.New("plain error without secrets")
	if got := sanitizeError(plain); got != plain {
		t.Fatalf("expected original plain error to be preserved, got %v", got)
	}
}

func TestFetchAndValidSanitizesErrors(t *testing.T) {
	noopReport := func(string) {}

	t.Run("URL 解析失败错误脱敏", func(t *testing.T) {
		dir := t.TempDir()
		rawURL := "https://alice:mysecretpass@sub.example.com:badport/api/sub?token=super_secret_token&flag=clash"
		err := FetchAndValid(dir, rawURL, true, noopReport)
		if err == nil {
			t.Fatal("expected url parse error, got nil")
		}

		msg := err.Error()
		for _, leaked := range []string{"alice", "mysecretpass", "super_secret_token", "clash"} {
			if strings.Contains(msg, leaked) {
				t.Errorf("error message leaked %q: %s", leaked, msg)
			}
		}
		if !strings.Contains(msg, "https://***@sub.example.com:badport/api/sub?token=***&flag=***") {
			t.Errorf("expected sanitized url in error message, got: %s", msg)
		}
	})

	t.Run("不支持的 Scheme 错误脱敏", func(t *testing.T) {
		dir := t.TempDir()
		rawURL := "ftp://bob:topsecret@sub.example.com/config.yaml?token=ftp_token_999"
		err := FetchAndValid(dir, rawURL, true, noopReport)
		if err == nil {
			t.Fatal("expected unsupported scheme error, got nil")
		}

		msg := err.Error()
		for _, leaked := range []string{"bob", "topsecret", "ftp_token_999"} {
			if strings.Contains(msg, leaked) {
				t.Errorf("error message leaked %q: %s", leaked, msg)
			}
		}
		if !strings.Contains(msg, "ftp://***@sub.example.com/config.yaml?token=***") {
			t.Errorf("expected sanitized url in error message, got: %s", msg)
		}
	})

	t.Run("HTTP 连接失败错误脱敏", func(t *testing.T) {
		// 申请一个临时本地端口并立即关闭，稳定触发本地连接拒绝错误（无需外网）
		ln, err := net.Listen("tcp", "127.0.0.1:0")
		if err != nil {
			t.Fatalf("listen failed: %v", err)
		}
		addr := ln.Addr().String()
		_ = ln.Close()

		dir := t.TempDir()
		rawURL := "http://user1:pass1@" + addr + "/api/sub?token=secret_http_token&flag=meta"
		err = FetchAndValid(dir, rawURL, true, noopReport)
		if err == nil {
			t.Fatal("expected http connection error, got nil")
		}

		msg := err.Error()
		for _, leaked := range []string{"user1", "pass1", "secret_http_token", "meta"} {
			if strings.Contains(msg, leaked) {
				t.Errorf("error message leaked %q: %s", leaked, msg)
			}
		}
		wantPrefix := "http://***@" + addr + "/api/sub?token=***&flag=***"
		if !strings.Contains(msg, wantPrefix) {
			t.Errorf("expected sanitized url %q in error message, got: %s", wantPrefix, msg)
		}
	})
}

func TestNormalizeSubscriptionExpire(t *testing.T) {
	cases := []struct {
		name string
		raw  int64
		want int64
	}{
		{name: "零值（无到期时间）", raw: 0, want: 0},
		{name: "负数归零", raw: -12345, want: 0},
		{name: "标准秒级时间戳", raw: 1700000000, want: 1700000000000},
		{name: "阈值边界以下（秒级）", raw: 999_999_999_999, want: 999_999_999_999_000},
		{name: "毫秒阈值边界", raw: 1_000_000_000_000, want: 1_000_000_000_000},
		{name: "已是毫秒级时间戳不再乘以1000", raw: 1767225600000, want: 1767225600000},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			if got := normalizeSubscriptionExpire(tc.raw); got != tc.want {
				t.Fatalf("normalizeSubscriptionExpire(%d) = %d, want %d", tc.raw, got, tc.want)
			}
		})
	}
}

func TestReportSubscriptionInfoExpireCompat(t *testing.T) {
	parsedURL, _ := U.Parse("https://sub.example.com/sub")

	cases := []struct {
		name       string
		userinfo   string
		wantExpire int64
	}{
		{
			name:       "秒级 expire 转毫秒",
			userinfo:   "upload=1024; download=2048; total=1048576; expire=1700000000",
			wantExpire: 1700000000000,
		},
		{
			name:       "毫秒级 expire 保持原值防溢出",
			userinfo:   "upload=1024; download=2048; total=1048576; expire=1767225600000",
			wantExpire: 1767225600000,
		},
		{
			name:       "缺失 expire 时为 0",
			userinfo:   "upload=100; download=200; total=300",
			wantExpire: 0,
		},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			var reported string
			reportSubscriptionInfo(
				fetchHeader{SubscriptionUserInfo: tc.userinfo},
				parsedURL,
				func(s string) { reported = s },
			)

			if reported == "" {
				t.Fatal("expected subscription info status to be reported")
			}

			var status Status
			if err := json.Unmarshal([]byte(reported), &status); err != nil {
				t.Fatalf("unmarshal status failed: %v", err)
			}
			if status.SubExpire == nil {
				t.Fatal("expected SubExpire to be non-nil")
			}
			if *status.SubExpire != tc.wantExpire {
				t.Fatalf("SubExpire = %d, want %d", *status.SubExpire, tc.wantExpire)
			}
		})
	}
}
