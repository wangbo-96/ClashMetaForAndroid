package tunnel

import (
	"strconv"
	"strings"

	"cfa/native/app"

	C "github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/tunnel/statistic"
)

// ConnectionItem 表示单条活跃连接的快照信息，字段与 Kotlin 层 ConnectionItem 一一对应。
type ConnectionItem struct {
	ID              string   `json:"id"`
	Upload          int64    `json:"upload"`
	Download        int64    `json:"download"`
	Start           int64    `json:"start"`
	Network         string   `json:"network"`
	Type            string   `json:"type"`
	SourceIP        string   `json:"sourceIP"`
	SourcePort      string   `json:"sourcePort"`
	DestinationIP   string   `json:"destinationIP"`
	DestinationPort string   `json:"destinationPort"`
	Host            string   `json:"host"`
	SniffHost       string   `json:"sniffHost"`
	Process         string   `json:"process"`
	Uid             int      `json:"uid"`
	Rule            string   `json:"rule"`
	RulePayload     string   `json:"rulePayload"`
	Chains          []string `json:"chains"`
}

// ConnectionSnapshot 表示活跃连接与总流量/内存统计快照。
type ConnectionSnapshot struct {
	DownloadTotal int64             `json:"downloadTotal"`
	UploadTotal   int64             `json:"uploadTotal"`
	Memory        int64             `json:"memory"`
	Connections   []*ConnectionItem `json:"connections"`
}

// buildConnectionItem 将 mihomo TrackerInfo 转换为可序列化的 ConnectionItem。
func buildConnectionItem(info *statistic.TrackerInfo) *ConnectionItem {
	if info == nil {
		return nil
	}

	chains := make([]string, len(info.Chain))
	copy(chains, info.Chain)

	item := &ConnectionItem{
		ID:          info.UUID.String(),
		Upload:      info.UploadTotal.Load(),
		Download:    info.DownloadTotal.Load(),
		Rule:        info.Rule,
		RulePayload: info.RulePayload,
		Chains:      chains,
	}

	if !info.Start.IsZero() {
		item.Start = info.Start.UnixMilli()
	}

	if meta := info.Metadata; meta != nil {
		item.Network = meta.NetWork.String()
		item.Type = meta.Type.String()
		if meta.SrcIP.IsValid() {
			item.SourceIP = meta.SrcIP.Unmap().String()
		}
		if meta.SrcPort > 0 {
			item.SourcePort = strconv.FormatUint(uint64(meta.SrcPort), 10)
		}
		if meta.DstIP.IsValid() {
			item.DestinationIP = meta.DstIP.Unmap().String()
		}
		if meta.DstPort > 0 {
			item.DestinationPort = strconv.FormatUint(uint64(meta.DstPort), 10)
		}
		item.Host = meta.Host
		item.SniffHost = meta.SniffHost
		item.Process = meta.Process
		item.Uid = int(meta.Uid)
		// Android TUN 场景下若 Metadata 未写入进程名，按已安装应用 UID 映射表补充包名
		if item.Process == "" && item.Uid > 0 {
			item.Process = app.QueryAppByUid(item.Uid)
		}
	}

	return item
}

// buildConnectionSnapshot 将 mihomo Snapshot 与最新 RSS 内存值转换为 ConnectionSnapshot。
func buildConnectionSnapshot(snap *statistic.Snapshot, memoryBytes int64) *ConnectionSnapshot {
	result := &ConnectionSnapshot{
		Memory:      memoryBytes,
		Connections: make([]*ConnectionItem, 0),
	}
	if snap == nil {
		return result
	}

	result.DownloadTotal = snap.DownloadTotal
	result.UploadTotal = snap.UploadTotal
	result.Connections = make([]*ConnectionItem, 0, len(snap.Connections))

	for _, info := range snap.Connections {
		if item := buildConnectionItem(info); item != nil {
			result.Connections = append(result.Connections, item)
		}
	}

	return result
}

// QueryConnections 查询当前活跃连接列表、内核进程内存与累计上下行字节数。
func QueryConnections() *ConnectionSnapshot {
	// 先调用 Memory() 刷新 RSS 采样，再读取 Snapshot()，避免 snapshot.Memory 为旧值
	memoryBytes := int64(statistic.DefaultManager.Memory())
	snap := statistic.DefaultManager.Snapshot()

	return buildConnectionSnapshot(snap, memoryBytes)
}

// CloseConnection 按连接 ID 断开单条活跃连接；连接存在时关闭并返回 true。
func CloseConnection(id string) bool {
	trimmed := strings.TrimSpace(id)
	if trimmed == "" {
		return false
	}

	conn := statistic.DefaultManager.Get(trimmed)
	if conn == nil {
		return false
	}

	_ = conn.Close()
	return true
}

func CloseAllConnections() {
	statistic.DefaultManager.Range(func(c statistic.Tracker) bool {
		_ = c.Close()
		return true
	})
}

func closeMatch(filter func(conn C.Connection) bool) {
	statistic.DefaultManager.Range(func(c statistic.Tracker) bool {
		if filter(c) {
			_ = c.Close()
		}
		return true
	})
}

func closeConnByGroup(name string) {
	closeMatch(func(conn C.Connection) bool {
		for _, c := range conn.Chains() {
			if c == name {
				return true
			}
		}

		return false
	})
}
