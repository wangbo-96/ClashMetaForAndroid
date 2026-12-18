package tunnel

import (
	"strings"

	"github.com/metacubex/mihomo/log"
	"github.com/metacubex/mihomo/tunnel"
)

func QueryMode() string {
	return tunnel.Mode().String()
}

// SetMode 解析模式名称并热切换内核运行模式（rule / global / direct），不触发配置重载。
func SetMode(rawMode string) bool {
	normalized := strings.ToLower(strings.TrimSpace(rawMode))
	parsedMode, ok := tunnel.ModeMapping[normalized]
	if !ok {
		log.Warnln("Set tunnel mode failed: unsupported mode `%s`", rawMode)
		return false
	}

	tunnel.SetMode(parsedMode)
	log.Infoln("Set tunnel mode -> %s", parsedMode.String())

	return true
}
