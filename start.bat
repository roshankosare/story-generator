@echo off
setlocal EnableExtensions

set "ROOT=%~dp0"
set "API_DIR=%ROOT%api"
set "WEB_DIR=%ROOT%web"

echo ==========================================
echo   StoryForge - Launching API and Frontend
echo ==========================================

:: Check Maven (prefer global mvn, fallback to mvnw.cmd)
where mvn >nul 2>&1
if %ERRORLEVEL%==0 (
    set "MVN_CMD=mvn -B spring-boot:run"
) else (
    set "MVN_CMD=mvnw.cmd -B spring-boot:run"
)

:: Check Node/npm
where npm >nul 2>&1
if not %ERRORLEVEL%==0 (
    echo [ERROR] npm was not found on PATH. Please install Node.js first.
    pause
    exit /b 1
)

:: Install frontend dependencies if missing
if not exist "%WEB_DIR%\node_modules" (
    echo [INFO] Installing frontend dependencies in web\...
    pushd "%WEB_DIR%"
    call npm install
    if not %ERRORLEVEL%==0 (
        popd
        echo [ERROR] npm install failed.
        pause
        exit /b 1
    )
    popd
)

:: Non-blocking check for local llama.cpp servers
curl.exe -s --max-time 2 http://localhost:8080/v1/models >nul 2>&1
if not %ERRORLEVEL%==0 (
    echo [WARN] llama.cpp chat server not detected on http://localhost:8080/v1
) else (
    echo [OK]   llama.cpp chat server detected on http://localhost:8080/v1
)

curl.exe -s --max-time 2 http://localhost:8081/v1/models >nul 2>&1
if not %ERRORLEVEL%==0 (
    echo [WARN] llama.cpp embedding server not detected on http://localhost:8081/v1
) else (
    echo [OK]   llama.cpp embedding server detected on http://localhost:8081/v1
)

echo.
echo [INFO] Starting Spring Boot API on http://localhost:8082 ...
start "StoryForge API (8082)" /D "%API_DIR%" cmd /k "%MVN_CMD%"

echo [INFO] Starting React Frontend on http://localhost:5173 ...
start "StoryForge Web (5173)" /D "%WEB_DIR%" cmd /k "npm run dev -- --port 5173"

echo.
echo [INFO] Waiting for http://localhost:5173 to be ready...
for /L %%I in (1,1,20) do (
    curl.exe -s --max-time 1 http://localhost:5173 >nul 2>&1
    if not errorlevel 1 (
        echo [OK]   Opening http://localhost:5173 in your browser...
        start "" "http://localhost:5173"
        goto :done
    )
    ping -n 2 127.0.0.1 >nul
)

echo [INFO] Open http://localhost:5173 in your browser once Vite finishes starting.

:done
echo.
echo API:      http://localhost:8082
echo Frontend: http://localhost:5173
echo Run stop.bat to stop both servers.
endlocal
