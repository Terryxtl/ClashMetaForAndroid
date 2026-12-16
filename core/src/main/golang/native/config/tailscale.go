package config

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	P "path"
	"sort"
	"strings"
	"sync"

	"github.com/metacubex/mihomo/common/orderedmap"
	"github.com/metacubex/mihomo/config"
	C "github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/log"
)

// TailscaleProxyName is the name of the injected Tailscale (tsnet) proxy.
const TailscaleProxyName = "Tailscale"

// tailscaleStateRoot holds one state directory per auth key, relative to the
// home directory.
const tailscaleStateRoot = "tailscale"

// Tailscale joins the device to a tailnet through mihomo's tsnet outbound.
type Tailscale struct {
	AuthKey  string `json:"authKey"`
	Hostname string `json:"hostname"`
	// Rules routes tailnet addresses and MagicDNS names to the Tailscale
	// proxy ahead of the profile's own rules.
	Rules bool `json:"rules"`
}

var (
	tailscaleLock sync.Mutex
	tailscale     *Tailscale
)

// SetTailscale sets (or clears, with an empty string) the Tailscale node
// used by subsequent loads.
func SetTailscale(content string) error {
	tailscaleLock.Lock()
	defer tailscaleLock.Unlock()

	tailscale = nil

	if strings.TrimSpace(content) == "" {
		return nil
	}

	t := &Tailscale{}
	if err := json.Unmarshal([]byte(content), t); err != nil {
		return err
	}

	t.AuthKey = strings.TrimSpace(t.AuthKey)
	if t.AuthKey == "" {
		return errors.New("tailscale: auth key is empty")
	}

	tailscale = t

	return nil
}

func currentTailscale() *Tailscale {
	tailscaleLock.Lock()
	defer tailscaleLock.Unlock()

	return tailscale
}

// tailscaleStateDir keys the node state by auth key, so a new key logs in
// again instead of reusing the node registered with the previous one.
func tailscaleStateDir(authKey string) string {
	sum := sha256.Sum256([]byte(authKey))

	return P.Join(tailscaleStateRoot, hex.EncodeToString(sum[:8]))
}

// pruneTailscaleState removes the state of nodes registered with other keys.
func pruneTailscaleState(authKey string) {
	root := C.Path.Resolve(tailscaleStateRoot)
	keep := P.Base(tailscaleStateDir(authKey))

	entries, err := os.ReadDir(root)
	if err != nil {
		return
	}

	for _, e := range entries {
		if e.Name() == keep {
			continue
		}
		if err := os.RemoveAll(P.Join(root, e.Name())); err != nil {
			log.Warnln("[APP] remove tailscale state %s: %s", e.Name(), err.Error())
		}
	}
}

var tailscaleRules = []string{
	"IP-CIDR,100.64.0.0/10," + TailscaleProxyName + ",no-resolve",
	"IP-CIDR6,fd7a:115c:a1e0::/48," + TailscaleProxyName + ",no-resolve",
	"DOMAIN-SUFFIX,ts.net," + TailscaleProxyName,
}

// pinIncludeAll expands include-all in every group from the profile's own
// proxies, so injected proxies are not pulled into load-balance or url-test
// groups.
func pinIncludeAll(cfg *config.RawConfig) {
	allProxies := make([]string, 0, len(cfg.Proxy))
	for _, p := range cfg.Proxy {
		name, _ := p["name"].(string)
		allProxies = append(allProxies, name)
	}
	sort.Strings(allProxies) // same order mihomo uses for include-all

	for _, g := range cfg.ProxyGroup {
		expandIncludeAllProxies(g, allProxies, len(cfg.ProxyProvider) > 0)
	}
}

// patchTailscale adds the Tailscale proxy and, if asked, rules sending
// tailnet traffic to it. A nil t changes nothing.
func patchTailscale(cfg *config.RawConfig, t *Tailscale) error {
	if t == nil {
		return nil
	}

	for _, p := range cfg.Proxy {
		if name, _ := p["name"].(string); name == TailscaleProxyName {
			return fmt.Errorf("tailscale: profile already contains a proxy named `%s`", TailscaleProxyName)
		}
	}
	for _, g := range cfg.ProxyGroup {
		if groupName(g) == TailscaleProxyName {
			return fmt.Errorf("tailscale: profile already contains a group named `%s`", TailscaleProxyName)
		}
	}

	pinIncludeAll(cfg)

	mapping := map[string]any{
		"name":      TailscaleProxyName,
		"type":      "tailscale",
		"auth-key":  t.AuthKey,
		"state-dir": tailscaleStateDir(t.AuthKey),
		"udp":       true,
	}
	if t.Hostname != "" {
		mapping["hostname"] = t.Hostname
	}

	cfg.Proxy = append(cfg.Proxy, mapping)

	if t.Rules {
		cfg.Rule = append(append([]string{}, tailscaleRules...), cfg.Rule...)

		// MagicDNS names only resolve inside the tailnet, which matters
		// when the profile does not use fake-ip.
		if cfg.DNS.NameServerPolicy == nil {
			cfg.DNS.NameServerPolicy = orderedmap.New[string, any]()
		}
		if _, ok := cfg.DNS.NameServerPolicy.Get("+.ts.net"); !ok {
			cfg.DNS.NameServerPolicy.Set("+.ts.net", "tailscale://"+TailscaleProxyName)
		}
	}

	return nil
}

// closeTailscale stops Tailscale nodes of a replaced configuration right
// away. Otherwise they keep running until collected, next to the new node
// sharing their state.
func closeTailscale(proxies map[string]C.Proxy) {
	for _, p := range proxies {
		if p.Type() != C.Tailscale {
			continue
		}
		if err := p.Close(); err != nil {
			log.Warnln("[APP] close tailscale %s: %s", p.Name(), err.Error())
		}
	}
}
