//go:build !(android && cmfa)

package app

// 非 Android/cmfa 宿主环境（如本地 go test）下的空实现，避免依赖仅在 android && cmfa 标签下编译的 mihomo DNS 补丁。
func NotifyDnsChanged(_ string) {
}
