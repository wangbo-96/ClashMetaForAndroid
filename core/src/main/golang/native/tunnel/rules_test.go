package tunnel

import (
	"testing"
	"time"

	C "github.com/metacubex/mihomo/constant"
	P "github.com/metacubex/mihomo/constant/provider"
)

type stubRule struct {
	ruleType C.RuleType
	payload  string
	adapter  string
}

func (s *stubRule) RuleType() C.RuleType                              { return s.ruleType }
func (s *stubRule) Match(*C.Metadata, C.RuleMatchHelper) (bool, string) { return false, "" }
func (s *stubRule) Adapter() string                                   { return s.adapter }
func (s *stubRule) Payload() string                                   { return s.payload }
func (s *stubRule) ProviderNames() []string                           { return nil }

type stubGeoRule struct {
	stubRule
	size int
}

func (g *stubGeoRule) GetRecodeSize() int { return g.size }

type stubRuleWrapper struct {
	inner     C.Rule
	disabled  bool
	hitCount  uint64
	missCount uint64
	hitAt     time.Time
}

func (w *stubRuleWrapper) RuleType() C.RuleType                              { return w.inner.RuleType() }
func (w *stubRuleWrapper) Match(*C.Metadata, C.RuleMatchHelper) (bool, string) { return false, "" }
func (w *stubRuleWrapper) Adapter() string                                   { return w.inner.Adapter() }
func (w *stubRuleWrapper) Payload() string                                   { return w.inner.Payload() }
func (w *stubRuleWrapper) ProviderNames() []string                           { return nil }
func (w *stubRuleWrapper) SetDisabled(v bool)                                { w.disabled = v }
func (w *stubRuleWrapper) IsDisabled() bool                                  { return w.disabled }
func (w *stubRuleWrapper) HitCount() uint64                                  { return w.hitCount }
func (w *stubRuleWrapper) HitAt() time.Time                                  { return w.hitAt }
func (w *stubRuleWrapper) MissCount() uint64                                 { return w.missCount }
func (w *stubRuleWrapper) MissAt() time.Time                                 { return time.Time{} }
func (w *stubRuleWrapper) Unwrap() C.Rule                                    { return w.inner }

type stubRuleProvider struct {
	count int
}

func (p *stubRuleProvider) Name() string                                      { return "reject" }
func (p *stubRuleProvider) VehicleType() P.VehicleType                        { return P.HTTP }
func (p *stubRuleProvider) Type() P.ProviderType                              { return P.Rule }
func (p *stubRuleProvider) Initial() error                                    { return nil }
func (p *stubRuleProvider) Update() error                                     { return nil }
func (p *stubRuleProvider) Behavior() P.RuleBehavior                          { return P.Domain }
func (p *stubRuleProvider) Count() int                                        { return p.count }
func (p *stubRuleProvider) Match(*C.Metadata, C.RuleMatchHelper) bool         { return false }
func (p *stubRuleProvider) Strategy() any                                     { return nil }

func TestBuildRuleItemsAndSetRuleDisabled(t *testing.T) {
	hitTime := time.UnixMilli(1767225600456)
	wrappedGeo := &stubRuleWrapper{
		inner: &stubGeoRule{
			stubRule: stubRule{ruleType: C.GEOIP, payload: "CN", adapter: "DIRECT"},
			size:     4200,
		},
		disabled:  false,
		hitCount:  15,
		missCount: 3,
		hitAt:     hitTime,
	}
	plainRule := &stubRule{ruleType: C.DomainSuffix, payload: "google.com", adapter: "PROXY"}
	ruleSet := &stubRuleWrapper{
		inner: &stubRule{ruleType: C.RuleSet, payload: "reject", adapter: "REJECT"},
	}

	rawRules := []C.Rule{wrappedGeo, plainRule, ruleSet}
	providers := map[string]P.RuleProvider{
		"reject": &stubRuleProvider{count: 888},
	}

	items := buildRuleItems(rawRules, providers)
	if len(items) != 3 {
		t.Fatalf("len(items) = %d, want 3", len(items))
	}

	if items[0].Index != 0 || items[0].Type != "GeoIP" || items[0].Payload != "CN" || items[0].Proxy != "DIRECT" {
		t.Errorf("unexpected item[0] base fields: %+v", items[0])
	}
	if items[0].Size != 4200 || items[0].HitCount != 15 || items[0].MissCount != 3 || items[0].HitAt != hitTime.UnixMilli() || items[0].Disabled {
		t.Errorf("unexpected item[0] stats/size: %+v", items[0])
	}

	if items[1].Index != 1 || items[1].Size != -1 || items[1].HitCount != 0 {
		t.Errorf("unexpected item[1]: %+v", items[1])
	}

	if items[2].Index != 2 || items[2].Type != "RuleSet" || items[2].Size != 888 {
		t.Errorf("unexpected item[2]: %+v", items[2])
	}

	// 越界下标与非 RuleWrapper 规则应安全返回 false
	if setRuleDisabledIn(rawRules, -1, true) {
		t.Fatal("negative index should return false")
	}
	if setRuleDisabledIn(rawRules, 3, true) {
		t.Fatal("out-of-bounds index should return false")
	}
	if setRuleDisabledIn(rawRules, 1, true) {
		t.Fatal("non-wrapper rule should return false")
	}

	// 支持 RuleWrapper 的规则应正常切换禁用与恢复
	if !setRuleDisabledIn(rawRules, 0, true) {
		t.Fatal("expected disabling wrapped rule to return true")
	}
	if !wrappedGeo.IsDisabled() {
		t.Fatal("expected wrapped rule to be disabled")
	}
	if !setRuleDisabledIn(rawRules, 0, false) {
		t.Fatal("expected re-enabling wrapped rule to return true")
	}
	if wrappedGeo.IsDisabled() {
		t.Fatal("expected wrapped rule to be enabled")
	}
}
