package config

import (
	"context"
	"fmt"
	"os"
	"runtime"
	"strings"
	"sync/atomic"
	"time"

	"github.com/metacubex/mihomo/common/utils"
	"github.com/metacubex/mihomo/component/geodata"
	_ "github.com/metacubex/mihomo/component/geodata/standard"
	"github.com/metacubex/mihomo/component/mmdb"
	"github.com/metacubex/mihomo/component/resource"
	"github.com/metacubex/mihomo/component/updater"
	mihomoConfig "github.com/metacubex/mihomo/config"
	C "github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/log"
	"github.com/oschwald/maxminddb-golang"
	"golang.org/x/sync/errgroup"
)

const geoDownloadTimeout = 90 * time.Second

var geoUpdating atomic.Bool

// normalizeGeoTarget 校验并归一化 Geo 数据库更新目标。
func normalizeGeoTarget(raw string) (string, error) {
	normalized := strings.ToLower(strings.TrimSpace(raw))
	switch normalized {
	case "all", "geoip", "geosite", "mmdb", "asn":
		return normalized, nil
	default:
		return "", fmt.Errorf("unsupported geo database target: %s", raw)
	}
}

// ensureGeoUrlsInitialized 确保 4 个 Geo 下载地址在未加载配置或未显式覆写时具备 mihomo 默认值。
func ensureGeoUrlsInitialized() {
	defaults := mihomoConfig.DefaultRawConfig().GeoXUrl
	if strings.TrimSpace(geodata.GeoIpUrl()) == "" {
		geodata.SetGeoIpUrl(defaults.GeoIp)
	}
	if strings.TrimSpace(geodata.GeoSiteUrl()) == "" {
		geodata.SetGeoSiteUrl(defaults.GeoSite)
	}
	if strings.TrimSpace(geodata.MmdbUrl()) == "" {
		geodata.SetMmdbUrl(defaults.Mmdb)
	}
	if strings.TrimSpace(geodata.ASNUrl()) == "" {
		geodata.SetASNUrl(defaults.ASN)
	}
}

// downloadAndVerifyMaxmindDB 用于本地缺失或损坏 MMDB/ASN 文件时直接下载校验落盘，
// 避免直接调用 updater.UpdateMMDB/UpdateASN 触发 mmdb.IPInstance/ASNInstance 的 log.Fatalln。
func downloadAndVerifyMaxmindDB(label, downloadURL, targetPath string, reload func()) error {
	vehicle := resource.NewHTTPVehicle(downloadURL, targetPath, "", nil, geoDownloadTimeout, 0)
	var oldHash utils.HashType
	if buf, err := os.ReadFile(vehicle.Path()); err == nil {
		oldHash = utils.MakeHash(buf)
	}

	data, hash, err := vehicle.Read(context.Background(), oldHash)
	if err != nil {
		return fmt.Errorf("can't download %s database file: %w", label, err)
	}
	if oldHash.Equal(hash) {
		return nil
	}
	if len(data) == 0 {
		return fmt.Errorf("can't download %s database file: no data", label)
	}

	instance, err := maxminddb.FromBytes(data)
	if err != nil {
		return fmt.Errorf("invalid %s database file: %s", label, err)
	}
	_ = instance.Close()

	defer reload()
	if err := vehicle.Write(data); err != nil {
		return fmt.Errorf("can't save %s database file: %w", label, err)
	}

	return nil
}

// updateMMDBSafe 在本地存在合法 MMDB 时复用 mihomo updater（先关 mmap Reader 再覆写），否则安全下载写入。
func updateMMDBSafe() error {
	if mmdb.Verify(C.Path.MMDB()) {
		return updater.UpdateMMDB()
	}
	return downloadAndVerifyMaxmindDB("MMDB", geodata.MmdbUrl(), C.Path.MMDB(), mmdb.ReloadIP)
}

// updateASNSafe 在本地存在合法 ASN 库时复用 mihomo updater（先关 mmap Reader 再覆写），否则安全下载写入。
func updateASNSafe() error {
	if mmdb.Verify(C.Path.ASN()) {
		return updater.UpdateASN()
	}
	return downloadAndVerifyMaxmindDB("ASN", geodata.ASNUrl(), C.Path.ASN(), mmdb.ReloadASN)
}

// UpdateGeoDatabases 按 target 在线更新 Geo 数据库（all / geoip / geosite / mmdb / asn），
// 返回的错误消息会经过 URL 与敏感密钥脱敏处理。
func UpdateGeoDatabases(target string) error {
	normalized, err := normalizeGeoTarget(target)
	if err != nil {
		return sanitizeError(err)
	}

	if !geoUpdating.CompareAndSwap(false, true) {
		return updater.ErrGetDatabaseUpdateSkip
	}
	defer geoUpdating.Store(false)
	defer runtime.GC()

	ensureGeoUrlsInitialized()
	log.Infoln("[GEO] Updating GEO database target=%s", normalized)

	switch normalized {
	case "geoip":
		err = updater.UpdateGeoIp()
	case "geosite":
		err = updater.UpdateGeoSite()
	case "mmdb":
		err = updateMMDBSafe()
	case "asn":
		err = updateASNSafe()
	case "all":
		group := errgroup.Group{}
		group.Go(updater.UpdateGeoIp)
		group.Go(updater.UpdateGeoSite)
		group.Go(updateMMDBSafe)
		group.Go(updateASNSafe)
		err = group.Wait()
	}

	if err != nil {
		sanitized := sanitizeError(err)
		log.Errorln("[GEO] Update GEO database target=%s failed: %s", normalized, sanitized.Error())
		return sanitized
	}

	log.Infoln("[GEO] Updated GEO database target=%s successfully", normalized)
	return nil
}
