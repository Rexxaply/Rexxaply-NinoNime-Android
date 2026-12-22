package cast

import (
	"encoding/json"
	"os"
	"testing"
)

// Contoh yang sama dihitung ulang di sisi HP (jvm-tests/CastModelsTest.kt).
func TestProofVector(t *testing.T) {
	raw, err := os.ReadFile("testdata/pasang.json")
	if err != nil {
		t.Fatal(err)
	}
	var v map[string]string
	if err := json.Unmarshal(raw, &v); err != nil {
		t.Fatal(err)
	}
	k := PairKey(v["kode"], v["sidik_jari"], v["nonce"])
	if hp, pc := Proof(k, "hp"), Proof(k, "pc|"+v["token"]); hp != v["bukti_hp"] || pc != v["bukti_pc"] {
		t.Fatalf("hp %s pc %s", hp, pc)
	}
}
