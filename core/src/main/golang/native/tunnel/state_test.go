package tunnel

import "testing"

func TestSetAndQueryMode(t *testing.T) {
	original := QueryMode()
	t.Cleanup(func() {
		_ = SetMode(original)
	})

	validCases := []struct {
		input string
		want  string
	}{
		{input: "Global", want: "global"},
		{input: "Direct", want: "direct"},
		{input: "Rule", want: "rule"},
		{input: "  global  ", want: "global"},
	}

	for _, tc := range validCases {
		if ok := SetMode(tc.input); !ok {
			t.Fatalf("SetMode(%q) = false, want true", tc.input)
		}
		if got := QueryMode(); got != tc.want {
			t.Fatalf("after SetMode(%q), QueryMode() = %q, want %q", tc.input, got, tc.want)
		}
	}

	// 不支持的模式（如已废弃的 Script 或空字符串）应返回 false 且不改变当前运行模式
	beforeInvalid := QueryMode()
	for _, invalid := range []string{"Script", "", "unknown"} {
		if ok := SetMode(invalid); ok {
			t.Fatalf("SetMode(%q) = true, want false", invalid)
		}
		if got := QueryMode(); got != beforeInvalid {
			t.Fatalf("invalid SetMode(%q) changed mode from %q to %q", invalid, beforeInvalid, got)
		}
	}
}
