//go:build windows

package app

import "syscall"

// setNonblock 在 Windows 宿主环境（本地 go test）下按句柄类型设置非阻塞模式。
func setNonblock(fd int) {
	_ = syscall.SetNonblock(syscall.Handle(fd), true)
}
