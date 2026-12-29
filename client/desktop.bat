@echo off
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
:loop
call gradlew.bat :composeApp:run --warning-mode none
goto loop