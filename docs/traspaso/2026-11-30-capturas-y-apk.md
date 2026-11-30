# Traspaso del 30 de noviembre de 2026: capturas del flujo nuevo y tamaño del APK

Para el Claude Code de VS Code, con el teléfono conectado por `adb`. Esta rama
(`traspaso/2026-11-30-capturas-y-apk`) parte de `main` y solo trae este archivo. Tus cambios van en una
rama nueva que salga de `main` (por ejemplo `evidencia/2026-11-30`).

## Reglas
- No fusiones a `main` ni hagas push a `main`.
- No imprimas, guardes ni pegues claves, tokens ni cadenas de conexión. `cecapi.claveApp` va solo en
  `local.properties`, que no se sube.
- Cuenta de demostración y sin datos personales en capturas y registros. Si sale algún dato personal,
  avisa antes de subir la imagen.
- Si no puedes comprobar algo, escribe "no comprobado". No estimes cifras ni inventes imágenes.

## Para qué
La memoria de estadía (capítulos IV y V) tiene dos huecos que solo se cierran con el teléfono y una
compilación:
1. Las Figuras 21 y 22 son del flujo de aceptación del 25 de noviembre. El 30 de noviembre cambió
   (commits `d53adf4` y `15044a3`): leer es opcional, con dos botones separados, y para aceptar basta
   la casilla de 18 años o más y Continuar.
2. El tamaño del APK de lanzamiento nunca se midió.

## A) Capturas del flujo nuevo
Teléfono de pruebas: Oppo CPH2387, Android 12.
1. `git pull` en `main` y compila e instala:
   `./gradlew testDebugUnitTest assembleDebug`
   Anota cuántas pruebas pasaron y si alguna falló.
2. Instalación limpia (borra los datos de la app) para que salga la pantalla de aceptación de la
   primera vez.
3. Toma tres capturas con `adb exec-out screencap -p > archivo.png`:
   - `aceptacion_1_botones.png`: los dos botones «Leer términos de uso» y «Leer políticas de privacidad».
   - `aceptacion_2_terminos.png`: con «Leer términos de uso» abierto.
   - `aceptacion_3_casilla.png`: con la casilla «Tengo 18 años o más y acepto…» marcada y el botón
     Continuar visible.
4. Guárdalas en `docs/evidencia/capturas/2026-11-30/` sin recortar ni editar.
5. Escribe en `docs/evidencia/evidencia_cap4_5.md` el texto que aparece en cada captura, para que las
   descripciones de la memoria sean exactas.

## B) Tamaño real del APK
1. Compila `assembleRelease`. Si no hay firma de lanzamiento, dilo y mide solo el de depuración.
2. Anota el tamaño exacto en MB del APK de depuración y del de lanzamiento, y el comando usado.
   Si solo mediste uno, di cuál.

## Qué entregar
- Rama con las capturas y la evidencia, sin fusionar.
- Un resumen corto: pruebas pasadas, qué capturas salieron, tamaños medidos y qué no se pudo.
  Con eso se actualiza el documento de la memoria.
