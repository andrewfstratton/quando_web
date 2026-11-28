package main

import (
	"fmt"

	"gopkg.in/yaml.v3"
)

func try(name, yamlStr string) {
	var out map[string]interface{}
	if err := yaml.Unmarshal([]byte(yamlStr), &out); err != nil {
		fmt.Printf("%-30q => ERROR: %v\n", yamlStr, err)
		return
	}
	b, _ := yaml.Marshal(out)
	fmt.Printf("%-30q => OK: %q\n", yamlStr, string(b))
}

func main() {
	// current broken line
	try("broken", "text: \"!\\\"???$%^&*()@~'#\"\"\n")
	// candidate fix: content ends with a literal double-quote (escaped)
	try("fixed-escaped-trailing", "text: \"!\\\"abc\\\"\"\n")
	// candidate fix: content ends without a quote
	try("fixed-no-trailing", "text: \"!\\\"abc\"\n")
}
