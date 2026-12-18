//go:build !windows

package app

import "syscall"

// setNonblock 在 Android/Unix 平台将内容描述符设为非阻塞模式。
func setNonblock(fd int) {
	_ = syscall.SetNonblock(fd, true)
}
