package config

import (
	"slices"
	"testing"

	"github.com/metacubex/mihomo/config"
	C "github.com/metacubex/mihomo/constant"
)

const tailscaleProfile = `
proxies:
  - {name: a, type: socks5, server: 192.0.2.1, port: 1080}
  - {name: b, type: socks5, server: 192.0.2.2, port: 1080}
proxy-groups:
  - {name: lb, type: load-balance, include-all: true, url: "https://example.com", interval: 300}
  - {name: sel, type: select, proxies: [lb, DIRECT]}
rules:
  - MATCH,sel
`

func TestPatchTailscale(t *testing.T) {
	t.Chdir(t.TempDir()) // the outbound resolves its state directory under the home directory
	C.SetHomeDir(".")

	raw, err := config.UnmarshalRawConfig([]byte(tailscaleProfile))
	if err != nil {
		t.Fatal(err)
	}

	ts := &Tailscale{AuthKey: "tskey-auth-test", Hostname: "phone", Rules: true}
	if err := patchTailscale(raw, ts); err != nil {
		t.Fatal(err)
	}

	want := append(append([]string{}, tailscaleRules...), "MATCH,sel")
	if !slices.Equal(raw.Rule, want) {
		t.Errorf("rules: got %v, want %v", raw.Rule, want)
	}

	if v, _ := raw.DNS.NameServerPolicy.Get("+.ts.net"); v != "tailscale://"+TailscaleProxyName {
		t.Errorf("nameserver-policy: got %v", v)
	}

	cfg, err := config.ParseRawConfig(raw)
	if err != nil {
		t.Fatal(err)
	}

	proxy := cfg.Proxies[TailscaleProxyName]
	if proxy == nil || proxy.Type() != C.Tailscale {
		t.Fatalf("tailscale proxy: got %v", proxy)
	}
	defer closeTailscale(cfg.Proxies)

	if members := toStringList(raw.ProxyGroup[0]["proxies"]); slices.Contains(members, TailscaleProxyName) {
		t.Errorf("include-all group picked up the tailscale proxy: %v", members)
	}
}

func TestPatchTailscaleWithoutRules(t *testing.T) {
	raw, err := config.UnmarshalRawConfig([]byte(tailscaleProfile))
	if err != nil {
		t.Fatal(err)
	}

	if err := patchTailscale(raw, &Tailscale{AuthKey: "k"}); err != nil {
		t.Fatal(err)
	}

	if !slices.Equal(raw.Rule, []string{"MATCH,sel"}) {
		t.Errorf("rules changed: %v", raw.Rule)
	}
	if raw.DNS.NameServerPolicy != nil {
		if _, ok := raw.DNS.NameServerPolicy.Get("+.ts.net"); ok {
			t.Error("nameserver-policy changed")
		}
	}
}

func TestPatchTailscaleNameTaken(t *testing.T) {
	raw, err := config.UnmarshalRawConfig([]byte(tailscaleProfile))
	if err != nil {
		t.Fatal(err)
	}
	raw.Proxy = append(raw.Proxy, map[string]any{"name": TailscaleProxyName, "type": "direct"})

	if err := patchTailscale(raw, &Tailscale{AuthKey: "k"}); err == nil {
		t.Error("no error for a duplicate name")
	}
}

func TestSetTailscale(t *testing.T) {
	t.Cleanup(func() { _ = SetTailscale("") })

	if err := SetTailscale(`{"authKey":"  "}`); err == nil || currentTailscale() != nil {
		t.Error("empty auth key accepted")
	}

	if err := SetTailscale(`{"authKey":" k ","rules":true}`); err != nil {
		t.Fatal(err)
	}
	if ts := currentTailscale(); ts == nil || ts.AuthKey != "k" || !ts.Rules {
		t.Errorf("got %+v", ts)
	}

	if tailscaleStateDir("k1") == tailscaleStateDir("k2") {
		t.Error("keys share a state directory")
	}
}
