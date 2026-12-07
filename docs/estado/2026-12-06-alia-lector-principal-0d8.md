# ALIA 0D8 — lector principal y navegación por gestos

Fecha: 2026-12-06  
Rama: `feature/alia-lector-principal-0d8`

## Qué es

ALIA es un lector de pantalla experimental para Android que:

- lee en voz alta el contenido accesible de la ventana activa;
- agrupa párrafos, listas y secciones para que la lectura sea natural;
- permite recorrer el contenido con gestos;
- dibuja un contorno azul sobre el bloque seleccionado;
- respeta TalkBack y el servicio de accesibilidad legado.

En la compilación **debug**, el servicio antiguo de CECAPI (descripción de imágenes/OCR)
se retira del manifiesto fusionado. Ajustes de accesibilidad muestra un único servicio:
**ALIA** (`PrototypeAccessibilityService`).

## Flujo de uso

1. La persona activa **ALIA** en Ajustes → Accesibilidad.
2. `PrototypeAccessibilityService.onServiceConnected()` comprueba que no haya TalkBack,
   otro lector hablado o el servicio legado.
3. Si no hay conflicto, activa automáticamente la navegación 0D
   (`nav_enabled=true`) y solicita exploración táctil.
4. A partir de ahí:
   - **Deslizar derecha/izquierda**: recorre los bloques de la categoría actual.
   - **Deslizar arriba/abajo**: cambia entre Todos, Interactivos, Encabezados y Texto.
   - **Doble toque**: activa el control seleccionado si es seguro.
5. Al desactivar ALIA, se retira la exploración táctil y el contorno.

## Cómo funciona por dentro

### 1. Recolección del árbol

`NavegacionAccesible.recolectar()` recorre `rootInActiveWindow` en profundidad:

- conserva texto, `contentDescription`, rol, acciones y límites de pantalla;
- descarta nodos sin etiqueta, duplicados y contenido fuera del viewport;
- usa dos pasadas: la primera detecta filas visibles de los desplazadores; la segunda
  completa listas/bloques que cruzan el borde inferior;
- marca `enViewport=true` solo para nodos que intersectan el área real de la ventana;
- el viewport se calcula con `getBoundsInScreen()` de la raíz activa y de cada ventana.

### 2. Agrupación semántica

`AgrupadorSemantico`:

- une fragmentos de una misma línea;
- une el número de lista con su texto;
- agrupa listas consecutivas y encabezados con su lista;
- conserva el orden visual y los rectángulos de cada parte para el contorno;
- propaga `enViewport` al bloque si alguna de sus partes es visible.

### 3. Categorías y navegación

`ClasificadorNavegacion` filtra los elementos por categoría:

- **Todos**: todo el contenido;
- **Interactivos**: controles accionables;
- **Encabezados**: nodos declarados como encabezado;
- **Texto e información**: texto no accionable.

`PrototypeAccessibilityService.moverNavegacion()` reconstruye la lista antes de cada
gesto, conserva el ancla semántica y empieza por el primer bloque **visible** cuando no
hay selección. `ContinuidadLectura` decide entre conservar el ancla o sincronizar con la
zona visible tras un desplazamiento.

### 4. Contorno azul

`ResaltadoVisual` usa una ventana `TYPE_ACCESSIBILITY_OVERLAY`. `GeometriaResaltado`
recorta, deduplica y une los rectángulos del bloque, y los convierte a coordenadas
locales de la vista con `getLocationOnScreen()` para evitar el desfase de 0D5b.

### 5. Memoria y restauración

`MemoriaNavegacion` guarda categoría, índice, clave estable, texto y rol. Al volver a
una ventana conocida intenta restaurar la posición; si el contexto cambió, reinicia en
Todos sin anunciar “Posición restaurada” en bucle.

### 6. Exclusividad y seguridad

- No usa OCR, visión artificial, captura de pantalla ni `mediaPlayback`.
- No modifica TalkBack ni el servicio legado.
- Si detecta TalkBack, otro lector hablado o el servicio legado, no activa la
  navegación ni solicita exploración táctil.
- El doble toque valida que el control siga siendo el mismo antes de actuar.

## Pruebas

- **387 pruebas unitarias, 0 fallos.**
- Cubren recolección, viewport, agrupación, listas, continuidad, categorías,
  geometría del contorno, doble toque, memoria y autoactivación.

## APK de referencia

`ALIA-0D8-auto-navegacion-06-12-2026.apk`

SHA-256: `2326b4e8d89c467023cdc7ba2c609e35c993a05c5e3ebd63fd4150ca80ed92b6`

Probada en Samsung Galaxy A55 (SM-A556E), Android 17/API 37.

## Alcance

Este cambio de manifiesto es **solo debug**. El APK de release conserva por ahora el
servicio antiguo; para llevar el lector nuevo a release hay que mover el servicio a
`main` y retirar allí el viejo.
