//go:build !linux

package platform

import "net"

// 非 Linux 宿主环境（如 Windows 本地运行 go test）下的兜底实现，不影响 Android/Linux 构建。
func ShouldBlockConnection() bool {
	return false
}

func QuerySocketUidFromProcFs(_, _ net.Addr) int {
	return -1
}
