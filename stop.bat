@echo off
setlocal EnableExtensions

echo Stopping StoryForge servers on ports 8082 (API) and 5173 (Frontend)...

powershell -NoProfile -Command "foreach ($p in 8082, 5173) { $conns = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue; foreach ($c in $conns) { Stop-Process -Id $c.OwningProcess -Force -ErrorAction SilentlyContinue; Write-Host ('Stopped PID ' + $c.OwningProcess + ' on port ' + $p) } }"

echo Done.
endlocal
