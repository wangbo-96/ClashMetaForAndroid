package config

import (
	"errors"
	"net"
	"strings"
	"testing"

	"github.com/metacubex/mihomo/component/geodata"
	"github.com/metacubex/mihomo/component/updater"
	"github.com/metacubex/mihomo/constant"
)

func TestNormalizeGeoTarget(t *testing.T) {
	valid := map[string]string{
		"all":       "all",
		"ALL":       "all",
		" geoip ":   "geoip",
		"GeoSite":   "geosite",
		"mmdb":      "mmdb",
		"ASN":       "asn",
	}

	for input, want := range valid {
		got, err := normalizeGeoTarget(input)
		if err != nil {
			t.Fatalf("normalizeGeoTarget(%q) unexpected error: %v", input, err)
		}
		if got != want {
			t.Fatalf("normalizeGeoTarget(%q) = %q, want %q", input, got, want)
		}
	}

	for _, invalid := range []string{"", "   ", "country", "geoip2", "unknown"} {
		if _, err := normalizeGeoTarget(invalid); err == nil {
			t.Fatalf("normalizeGeoTarget(%q) expected error, got nil", invalid)
		}
	}
}

func TestEnsureGeoUrlsInitialized(t *testing.T) {
	prevGeoIP := geodata.GeoIpUrl()
	prevGeoSite := geodata.GeoSiteUrl()
	prevMMDB := geodata.MmdbUrl()
	prevASN := geodata.ASNUrl()
	t.Cleanup(func() {
		geodata.SetGeoIpUrl(prevGeoIP)
		geodata.SetGeoSiteUrl(prevGeoSite)
		geodata.SetMmdbUrl(prevMMDB)
		geodata.SetASNUrl(prevASN)
	})

	geodata.SetGeoIpUrl("")
	geodata.SetGeoSiteUrl("")
	geodata.SetMmdbUrl("")
	geodata.SetASNUrl("")

	ensureGeoUrlsInitialized()

	if geodata.GeoIpUrl() == "" || geodata.GeoSiteUrl() == "" || geodata.MmdbUrl() == "" || geodata.ASNUrl() == "" {
		t.Fatalf("expected all default geo urls initialized, got geoip=%q geosite=%q mmdb=%q asn=%q",
			geodata.GeoIpUrl(), geodata.GeoSiteUrl(), geodata.MmdbUrl(), geodata.ASNUrl())
	}
}

func TestUpdateGeoDatabasesValidationAndSanitization(t *testing.T) {
	t.Run("非法 target 直接报错且不卡住更新锁", func(t *testing.T) {
		err := UpdateGeoDatabases("invalid_target")
		if err == nil {
			t.Fatal("expected error for invalid target, got nil")
		}
		if geoUpdating.Load() {
			t.Fatal("geoUpdating should remain false after invalid target")
		}
	})

	t.Run("并发重入返回跳过错误", func(t *testing.T) {
		geoUpdating.Store(true)
		t.Cleanup(func() {
			geoUpdating.Store(false)
		})

		err := UpdateGeoDatabases("geoip")
		if !errors.Is(err, updater.ErrGetDatabaseUpdateSkip) {
			t.Fatalf("expected ErrGetDatabaseUpdateSkip, got %v", err)
		}
	})

	t.Run("下载失败错误信息脱敏", func(t *testing.T) {
		prevHome := constant.Path.HomeDir()
		prevGeoIP := geodata.GeoIpUrl()
		constant.SetHomeDir(t.TempDir())
		t.Cleanup(func() {
			constant.SetHomeDir(prevHome)
			geodata.SetGeoIpUrl(prevGeoIP)
		})

		// 使用已关闭的本地端口稳定触发连接拒绝，验证 URL 凭据与查询令牌均被脱敏
		ln, err := net.Listen("tcp", "127.0.0.1:0")
		if err != nil {
			t.Fatalf("listen failed: %v", err)
		}
		addr := ln.Addr().String()
		_ = ln.Close()

		geodata.SetGeoIpUrl("http://geouser:geopass@" + addr + "/geoip.dat?token=secret_geo_token")

		err = UpdateGeoDatabases("geoip")
		if err == nil {
			t.Fatal("expected download error, got nil")
		}

		msg := err.Error()
		for _, secret := range []string{"geouser", "geopass", "secret_geo_token"} {
			if strings.Contains(msg, secret) {
				t.Errorf("error message leaked %q: %s", secret, msg)
			}
		}
		if !strings.Contains(msg, "http://***@"+addr+"/geoip.dat?token=***") {
			t.Errorf("expected sanitized URL in error message, got: %s", msg)
		}
	})
}
