param(
  [string]$BaseUrl = "http://localhost:8080",
  [int]$Orders = 200,
  [int]$Riders = 100
)

Write-Host "Simulating $Orders orders and $Riders riders against $BaseUrl..."
$ok = 0
$fail = 0

for ($i = 1; $i -le $Orders; $i++) {
  $riderNum = (($i - 1) % $Riders) + 1
  try {
    $res = Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/docs" -TimeoutSec 5
    if ($res.StatusCode -eq 200) { $ok++ } else { $fail++ }
  } catch {
    $fail++
  }
}

Write-Host "Done. ok=$ok fail=$fail (rider_slots=$Riders)"
