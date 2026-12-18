package tunnel

import (
	C "github.com/metacubex/mihomo/constant"
	P "github.com/metacubex/mihomo/constant/provider"
	"github.com/metacubex/mihomo/tunnel"
)

// RuleItem 表示单条分流规则及其运行时统计与禁用状态，字段与 Kotlin 层 RuleItem 一一对应。
type RuleItem struct {
	Index     int    `json:"index"`
	Type      string `json:"type"`
	Payload   string `json:"payload"`
	Proxy     string `json:"proxy"`
	Size      int    `json:"size"`
	HitCount  int64  `json:"hitCount"`
	MissCount int64  `json:"missCount"`
	HitAt     int64  `json:"hitAt"`
	Disabled  bool   `json:"disabled"`
}

// RuleList 表示当前加载的全部规则快照。
type RuleList struct {
	Rules []*RuleItem `json:"rules"`
}

// buildRuleItems 提取规则类型、载荷、策略组、规则集大小以及 RuleWrapper 统计字段。
func buildRuleItems(rawRules []C.Rule, ruleProviders map[string]P.RuleProvider) []*RuleItem {
	items := make([]*RuleItem, 0, len(rawRules))

	for index, rule := range rawRules {
		if rule == nil {
			continue
		}

		item := &RuleItem{
			Index:   index,
			Type:    rule.RuleType().String(),
			Payload: rule.Payload(),
			Proxy:   rule.Adapter(),
			Size:    -1,
		}

		if wrapper, ok := rule.(C.RuleWrapper); ok {
			item.Disabled = wrapper.IsDisabled()
			item.HitCount = int64(wrapper.HitCount())
			item.MissCount = int64(wrapper.MissCount())
			if hitAt := wrapper.HitAt(); !hitAt.IsZero() {
				item.HitAt = hitAt.UnixMilli()
			}
			if unwrapped := wrapper.Unwrap(); unwrapped != nil {
				rule = unwrapped
			}
		}

		if rule.RuleType() == C.GEOIP || rule.RuleType() == C.GEOSITE {
			if group, ok := rule.(C.RuleGroup); ok {
				item.Size = group.GetRecodeSize()
			}
		} else if rule.RuleType() == C.RuleSet && ruleProviders != nil {
			if rp, ok := ruleProviders[rule.Payload()]; ok && rp != nil {
				item.Size = rp.Count()
			}
		}

		items = append(items, item)
	}

	return items
}

// QueryRules 查询当前内核中所有分流规则及命中统计。
func QueryRules() *RuleList {
	return &RuleList{
		Rules: buildRuleItems(tunnel.Rules(), tunnel.RuleProviders()),
	}
}

// setRuleDisabledIn 在给定规则切片上执行边界校验并切换单条规则的禁用状态。
func setRuleDisabledIn(rawRules []C.Rule, index int, disabled bool) bool {
	if index < 0 || index >= len(rawRules) {
		return false
	}

	rule := rawRules[index]
	if rule == nil {
		return false
	}

	wrapper, ok := rule.(C.RuleWrapper)
	if !ok {
		return false
	}

	wrapper.SetDisabled(disabled)
	return true
}

// SetRuleDisabled 运行时动态禁用或恢复指定下标的分流规则。
func SetRuleDisabled(index int, disabled bool) bool {
	return setRuleDisabledIn(tunnel.Rules(), index, disabled)
}
