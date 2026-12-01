# Traspaso del 1 de diciembre de 2026: capturas para la memoria y prueba de las cuentas

Para el Claude Code de VS Code, con el teléfono conectado por `adb`. Esta rama
(`traspaso/2026-11-30-capturas-y-apk`) solo trae este archivo. Primero actualiza `main` (`git pull`: ya trae la
versión 1.2.0 con las cuentas en el servidor) y trabaja en una rama nueva que salga de `main`, por ejemplo
`evidencia/2026-12-01`. **Sube ahí las capturas** (o, si prefieres, en esta misma rama
`traspaso/2026-11-30-capturas-y-apk`): quien arma la memoria las toma de la rama que le digas.

## Reglas
- No fusiones a `main` ni hagas push a `main`.
- No imprimas, guardes ni pegues claves, tokens, códigos del correo ni cadenas de conexión.
- Cuenta de demostración y sin datos personales en capturas y registros. Si para crear una cuenta hace falta un
  correo, usa uno de prueba y no lo dejes visible en la captura (tápalo o recorta). Si sale otro dato personal,
  avisa antes de subir la imagen.
- Si no puedes comprobar algo, escribe "no comprobado". No lo supongas ni inventes cifras o imágenes.

## Para qué
La memoria de estadía (capítulos IV y V) todavía tiene capturas del 25 de noviembre, anteriores a dos cambios:
1. **Flujo de aceptación (30 de noviembre, commits `d53adf4` y `15044a3`):** leer es opcional, en dos botones
   separados, y para aceptar basta la casilla de 18 años o más y Continuar. → Figuras 22 y 23.
2. **Cuentas en el servidor (1 de diciembre, versión 1.2.0, commit `b411290`):** crear cuenta e iniciar sesión usan
   el servidor, con correo y código de 6 dígitos, y la contraseña se recupera por voz. → Figura 24 y la prueba.

El tamaño del APK ya se midió en GitHub Releases (324,380,756 bytes en `app-v1.2.0`); no hace falta repetirlo.

## A) Capturas (teléfono de pruebas Oppo CPH2387, Android 12)
1. Compila e instala desde `main`: `./gradlew testDebugUnitTest assembleDebug`.
   Anota cuántas pruebas pasaron y si alguna falló (incluye `CuentaAliaTest` y `DictadoDeDatosTest`).
2. Instalación limpia (borra los datos de la app) para que salga la pantalla de aceptación de la primera vez.
3. Toma con `adb exec-out screencap -p > archivo.png`, sin recortar ni editar (salvo tapar un correo):
   - `aceptacion_1_botones.png`: los dos botones «Leer términos de uso» y «Leer políticas de privacidad».
   - `aceptacion_2_terminos.png`: con «Leer términos de uso» abierto.
   - `aceptacion_3_casilla.png`: con la casilla «Tengo 18 años o más y acepto…» marcada y Continuar visible.
   - `crear_cuenta_correo.png`: la pantalla Crear cuenta con el campo del correo.
   - `crear_cuenta_codigo.png`: el paso en que pide el código que llegó al correo (sin mostrar el código).
   - `iniciar_sesion.png`: la pantalla de Iniciar sesión.
4. Guárdalas en `docs/evidencia/capturas/2026-12-01/`.
5. En `docs/evidencia/evidencia_cap4_5.md` escribe el texto que se ve en cada captura (para que las
   descripciones de la memoria sean exactas).

## B) Prueba de las cuentas del servidor (solo reporta lo que veas)
Para cada punto di "funcionó", "falló" (con el mensaje) o "no comprobado":
1. Crear una cuenta con correo y código (por voz y escribiendo).
2. Iniciar sesión con esa cuenta.
3. Iniciar sesión sin internet con la copia del teléfono (modo avión).
4. «Olvidé mi contraseña» por voz: pedir código y cambiar la contraseña.
5. Una pregunta a la inteligencia artificial con la sesión iniciada, y el mensaje que sale sin sesión.
6. Cerrar sesión y borrar la cuenta (con una cuenta de prueba).

## Qué entregar
- La rama con las capturas y la evidencia, sin fusionar, y el nombre de esa rama.
- Un resumen corto: pruebas pasadas o falladas, qué capturas salieron, el resultado de cada punto de B y lo que no
  se pudo. Con eso se actualiza el documento de la memoria.
