@echo off
setlocal
set "CGO_ENABLED=0"
go run -tags=win ./cmd/server
exit /b %ERRORLEVEL%