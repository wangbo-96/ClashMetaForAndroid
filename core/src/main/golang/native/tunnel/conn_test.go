package tunnel

import (
	"net/netip"
	"testing"
	"time"

	"cfa/native/app"

	"github.com/gofrs/uuid/v5"
	"github.com/metacubex/mihomo/common/atomic"
	C "github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/tunnel/statistic"
)

func TestBuildConnectionSnapshotAndItem(t *testing.T) {
	// nil 快照应安全返回非 nil 空数组并保留内存值
	empty := buildConnectionSnapshot(nil, 4096)
	if empty.Memory != 4096 || empty.Connections == nil || len(empty.Connections) != 0 {
		t.Fatalf("unexpected empty snapshot: %+v", empty)
	}

	app.NotifyInstallAppsChanged("10123:com.example.browser")
	t.Cleanup(func() {
		app.NotifyInstallAppsChanged("")
	})

	id := uuid.Must(uuid.NewV4())
	startTime := time.UnixMilli(1767225600123)
	origChains := C.Chain{"HK-01", "PROXY"}

	info := &statistic.TrackerInfo{
		UUID:          id,
		UploadTotal:   atomic.NewInt64(1234),
		DownloadTotal: atomic.NewInt64(5678),
		Start:         startTime,
		Chain:         origChains,
		Rule:          "DomainSuffix",
		RulePayload:   "example.com",
		Metadata: &C.Metadata{
			NetWork:   C.TCP,
			Type:      C.TUN,
			SrcIP:     netip.MustParseAddr("::ffff:172.19.0.1"),
			SrcPort:   54321,
			DstIP:     netip.MustParseAddr("93.184.216.34"),
			DstPort:   443,
			Host:      "www.example.com",
			SniffHost: "sniff.example.com",
			Process:   "",
			Uid:       10123,
		},
	}

	snap := &statistic.Snapshot{
		UploadTotal:   10000,
		DownloadTotal: 20000,
		Connections:   []*statistic.TrackerInfo{nil, info},
	}

	got := buildConnectionSnapshot(snap, 65536)
	if got.UploadTotal != 10000 || got.DownloadTotal != 20000 || got.Memory != 65536 {
		t.Fatalf("unexpected snapshot totals: %+v", got)
	}
	if len(got.Connections) != 1 {
		t.Fatalf("len(Connections) = %d, want 1", len(got.Connections))
	}

	item := got.Connections[0]
	if item.ID != id.String() {
		t.Errorf("ID = %q, want %q", item.ID, id.String())
	}
	if item.Upload != 1234 || item.Download != 5678 || item.Start != startTime.UnixMilli() {
		t.Errorf("unexpected stats: upload=%d download=%d start=%d", item.Upload, item.Download, item.Start)
	}
	if item.Network != "tcp" || item.Type != "Tun" {
		t.Errorf("unexpected network/type: %q / %q", item.Network, item.Type)
	}
	if item.SourceIP != "172.19.0.1" || item.SourcePort != "54321" {
		t.Errorf("unexpected source: %s:%s", item.SourceIP, item.SourcePort)
	}
	if item.DestinationIP != "93.184.216.34" || item.DestinationPort != "443" {
		t.Errorf("unexpected destination: %s:%s", item.DestinationIP, item.DestinationPort)
	}
	if item.Host != "www.example.com" || item.SniffHost != "sniff.example.com" {
		t.Errorf("unexpected host/sniffHost: %q / %q", item.Host, item.SniffHost)
	}
	if item.Process != "com.example.browser" || item.Uid != 10123 {
		t.Errorf("unexpected process/uid: %q / %d", item.Process, item.Uid)
	}
	if item.Rule != "DomainSuffix" || item.RulePayload != "example.com" {
		t.Errorf("unexpected rule: %q / %q", item.Rule, item.RulePayload)
	}
	if len(item.Chains) != 2 || item.Chains[0] != "HK-01" || item.Chains[1] != "PROXY" {
		t.Errorf("unexpected chains: %v", item.Chains)
	}

	// 修改原切片不影响已构建的快照副本
	origChains[0] = "MUTATED"
	if item.Chains[0] != "HK-01" {
		t.Errorf("item.Chains should be copied, got %v", item.Chains)
	}
}

func TestCloseConnectionInvalidID(t *testing.T) {
	if CloseConnection("") {
		t.Fatal("CloseConnection(\"\") = true, want false")
	}
	if CloseConnection("   ") {
		t.Fatal("CloseConnection(\"   \") = true, want false")
	}
	if CloseConnection("00000000-0000-0000-0000-000000000000") {
		t.Fatal("CloseConnection(nonexistent) = true, want false")
	}
}
