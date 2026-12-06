//go:build windows

package hotspot

import (
	"bytes"
	"encoding/base64"
	"encoding/binary"
	"errors"
	"fmt"
	"os/exec"
	"strings"
	"sync"
	"syscall"
	"unicode/utf16"
)

var hotspotMu sync.Mutex
var startedByQuando bool

const startScript = `
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTaskOperation = ([System.WindowsRuntimeSystemExtensions].GetMethods() |
  Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq ('IAsyncOperation' + [char]96 + '1') } |
  Select-Object -First 1)
$asTaskAction = ([System.WindowsRuntimeSystemExtensions].GetMethods() |
  Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncAction' } |
  Select-Object -First 1)
$null = [Windows.Networking.Connectivity.NetworkInformation, Windows.Networking.Connectivity, ContentType = WindowsRuntime]
$null = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringManager, Windows.Networking.NetworkOperators, ContentType = WindowsRuntime]
$null = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringOperationResult, Windows.Networking.NetworkOperators, ContentType = WindowsRuntime]
$null = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringAccessPointConfiguration, Windows.Networking.NetworkOperators, ContentType = WindowsRuntime]
$group = 'Quando Web Controller'
function Wait-Operation($operation, $resultType) {
  $task = $asTaskOperation.MakeGenericMethod($resultType).Invoke($null, @($operation))
  $null = $task.Wait()
  return $task.Result
}
function Wait-Action($action) {
  $task = $asTaskAction.Invoke($null, @($action))
  $null = $task.Wait()
}
function Ensure-FirewallRule {
  $adapter = Get-NetAdapter | Where-Object {
    $_.Status -eq 'Up' -and ($_.Name -like 'Local Area Connection*' -or $_.InterfaceDescription -like '*Wi-Fi Direct Virtual Adapter*')
  } | Select-Object -First 1
  if ($null -eq $adapter) { throw 'Could not find the active Windows Mobile Hotspot network adapter.' }

  $rules = @(Get-NetFirewallRule -Group $group -ErrorAction SilentlyContinue)
  $ready = @{}
  foreach ($rule in $rules) {
    $filter = Get-NetFirewallInterfaceFilter -AssociatedNetFirewallRule $rule
    if ($rule.Enabled -eq 'True' -and $filter.InterfaceAlias -contains $adapter.Name) {
      $ready[$rule.DisplayName] = $true
    }
  }
  if ($ready['Quando Web Hotspot'] -and $ready['Quando Web Hotspot mDNS']) { return }

  $escapedName = $adapter.Name.Replace("'", "''")
  $firewallScript = @'
$ErrorActionPreference = 'Stop'
Get-NetFirewallRule -DisplayName 'Quando Web Hotspot' -ErrorAction SilentlyContinue | Remove-NetFirewallRule
Get-NetFirewallRule -DisplayName 'Quando Web Hotspot mDNS' -ErrorAction SilentlyContinue | Remove-NetFirewallRule
New-NetFirewallRule -DisplayName 'Quando Web Hotspot' -Group '{0}' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 80,8080 -RemoteAddress 'LocalSubnet' -InterfaceAlias '{1}' -Profile Any | Out-Null
New-NetFirewallRule -DisplayName 'Quando Web Hotspot mDNS' -Group '{0}' -Direction Inbound -Action Allow -Protocol UDP -LocalPort 5353 -RemoteAddress 'LocalSubnet' -InterfaceAlias '{1}' -Profile Any | Out-Null
'@ -f $group, $escapedName
  $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($firewallScript))
  $powerShell = Join-Path $PSHOME 'powershell.exe'
  $arguments = "-NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand $encoded"
  $process = Start-Process -FilePath $powerShell -ArgumentList $arguments -Verb RunAs -Wait -PassThru -WindowStyle Hidden
  if ($process.ExitCode -ne 0) { throw 'Windows did not install the Quando hotspot firewall rule.' }
}
try {
  $profile = [Windows.Networking.Connectivity.NetworkInformation]::GetInternetConnectionProfile()
  if ($null -eq $profile) { throw 'Connect this PC to an internet source before starting its hotspot.' }
  $capability = [string][Windows.Networking.NetworkOperators.NetworkOperatorTetheringManager]::GetTetheringCapabilityFromConnectionProfile($profile)
  if ($capability -ne 'Enabled') { throw "Windows cannot start tethering: $capability" }

  $manager = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringManager]::CreateFromConnectionProfile($profile)
  $config = $manager.GetCurrentAccessPointConfiguration()
  $alreadyRunning = [string]$manager.TetheringOperationalState -eq 'On' -and $config.Ssid -eq 'Quando'
  $wasOn = [string]$manager.TetheringOperationalState -eq 'On'
  if ($alreadyRunning) {
    'HOTSPOT_ALREADY_RUNNING'
  } else {
    $oldSsid = $config.Ssid
    $oldPassphrase = $config.Passphrase
    $oldBand = $config.Band
    if ($wasOn) {
      $stopResult = Wait-Operation $manager.StopTetheringAsync() ([Windows.Networking.NetworkOperators.NetworkOperatorTetheringOperationResult])
      if ([string]$stopResult.Status -ne 'Success') { throw "Could not stop the current hotspot: $($stopResult.Status) $($stopResult.AdditionalErrorMessage)" }
    }

    try {
      $config.Ssid = 'Quando'
      Wait-Action $manager.ConfigureAccessPointAsync($config)
      $startResult = Wait-Operation $manager.StartTetheringAsync() ([Windows.Networking.NetworkOperators.NetworkOperatorTetheringOperationResult])
      if ([string]$startResult.Status -ne 'Success') { throw "Could not start the Quando hotspot: $($startResult.Status) $($startResult.AdditionalErrorMessage)" }
      'HOTSPOT_STARTED'
    } catch {
      $failure = $_.Exception.Message
      $restoreFailure = ''
      if ($wasOn) {
        try {
          $restore = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringAccessPointConfiguration]::new()
          $restore.Ssid = $oldSsid
          $restore.Passphrase = $oldPassphrase
          $restore.Band = $oldBand
          Wait-Action $manager.ConfigureAccessPointAsync($restore)
          $null = Wait-Operation $manager.StartTetheringAsync() ([Windows.Networking.NetworkOperators.NetworkOperatorTetheringOperationResult])
        } catch {
          $restoreFailure = $_.Exception.Message
        }
      }
      if ($restoreFailure) { throw "$failure; restoring the previous hotspot also failed: $restoreFailure" }
      throw $failure
    }
  }

  Ensure-FirewallRule
  'FIREWALL_READY'
} catch {
  [Console]::Error.WriteLine($_.Exception.Message)
  exit 1
}
`

const stopScript = `
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTaskOperation = ([System.WindowsRuntimeSystemExtensions].GetMethods() |
  Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq ('IAsyncOperation' + [char]96 + '1') } |
  Select-Object -First 1)
$null = [Windows.Networking.Connectivity.NetworkInformation, Windows.Networking.Connectivity, ContentType = WindowsRuntime]
$null = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringManager, Windows.Networking.NetworkOperators, ContentType = WindowsRuntime]
$null = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringOperationResult, Windows.Networking.NetworkOperators, ContentType = WindowsRuntime]
function Wait-Operation($operation, $resultType) {
  $task = $asTaskOperation.MakeGenericMethod($resultType).Invoke($null, @($operation))
  $null = $task.Wait()
  return $task.Result
}
try {
  $profile = [Windows.Networking.Connectivity.NetworkInformation]::GetInternetConnectionProfile()
  if ($null -eq $profile) { throw 'Could not find the internet connection used by the hotspot.' }
  $manager = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringManager]::CreateFromConnectionProfile($profile)
  if ([string]$manager.TetheringOperationalState -ne 'On') {
    'ALREADY_OFF'
    exit 0
  }
  $config = $manager.GetCurrentAccessPointConfiguration()
  if ($config.Ssid -ne 'Quando') { throw 'The active hotspot is no longer named Quando; leaving it running.' }
  $result = Wait-Operation $manager.StopTetheringAsync() ([Windows.Networking.NetworkOperators.NetworkOperatorTetheringOperationResult])
  if ([string]$result.Status -ne 'Success') { throw "Could not stop the Quando hotspot: $($result.Status) $($result.AdditionalErrorMessage)" }
  'STOPPED'
} catch {
  [Console]::Error.WriteLine($_.Exception.Message)
  exit 1
}
`

// StartQuando starts Windows Mobile Hotspot with the Quando SSID, preserving its current password.
func StartQuando() (StartResult, error) {
	hotspotMu.Lock()
	defer hotspotMu.Unlock()

	output, err := runPowerShell(startScript)
	result := StartResult{
		AlreadyRunning: hasOutputLine(output, "HOTSPOT_ALREADY_RUNNING"),
		StartedByApp:   startedByQuando || hasOutputLine(output, "HOTSPOT_STARTED"),
	}
	if hasOutputLine(output, "HOTSPOT_STARTED") {
		startedByQuando = true
	}
	result.StartedByApp = startedByQuando
	if err != nil {
		return result, err
	}
	if !hasOutputLine(output, "FIREWALL_READY") {
		return result, fmt.Errorf("hotspot started without confirming its firewall rule")
	}
	if !result.AlreadyRunning && !hasOutputLine(output, "HOTSPOT_STARTED") {
		return result, fmt.Errorf("unexpected response starting hotspot: %q", output)
	}
	return result, nil
}

// StopQuando stops the hotspot only when this process started it.
func StopQuando() (bool, error) {
	hotspotMu.Lock()
	defer hotspotMu.Unlock()

	if !startedByQuando {
		return false, nil
	}
	output, err := runPowerShell(stopScript)
	if err != nil {
		return false, err
	}
	if output != "STOPPED" && output != "ALREADY_OFF" {
		return false, fmt.Errorf("unexpected response stopping hotspot: %q", output)
	}
	startedByQuando = false
	return true, nil
}

func runPowerShell(script string) (string, error) {
	powerShell, err := exec.LookPath("powershell.exe")
	if err != nil {
		return "", fmt.Errorf("Windows PowerShell is unavailable: %w", err)
	}

	command := exec.Command(powerShell, "-NoProfile", "-NonInteractive", "-STA", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encodePowerShell(script))
	command.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	var stdout, stderr bytes.Buffer
	command.Stdout = &stdout
	command.Stderr = &stderr
	if err := command.Run(); err != nil {
		output := strings.TrimSpace(stdout.String())
		message := strings.TrimSpace(stderr.String())
		if message == "" {
			message = output
		}
		if message == "" {
			return output, fmt.Errorf("run Windows hotspot command: %w", err)
		}
		return output, errors.New(message)
	}
	return strings.TrimSpace(stdout.String()), nil
}

func hasOutputLine(output, expected string) bool {
	for _, line := range strings.Split(output, "\n") {
		if strings.TrimSpace(line) == expected {
			return true
		}
	}
	return false
}

func encodePowerShell(script string) string {
	units := utf16.Encode([]rune(script))
	encoded := make([]byte, len(units)*2)
	for i, unit := range units {
		binary.LittleEndian.PutUint16(encoded[i*2:], unit)
	}
	return base64.StdEncoding.EncodeToString(encoded)
}
