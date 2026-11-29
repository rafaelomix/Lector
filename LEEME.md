# Lector Voz (Android)

Lee PDFs en voz alta, los mensajes que llegan y el texto de la pantalla.

## Compilar
**Opción A – Android Studio:** File › Open › carpeta `LectorVoz` › Build › Build APK(s).

**Opción B – sin instalar nada (GitHub):** sube la carpeta a un repositorio de GitHub.
La pestaña *Actions* compila sola ("Compilar APK") y deja `app-debug.apk` para descargar en *Artifacts*.

## Primer uso en el móvil
1. Instala el APK (permite "instalar apps desconocidas").
2. **Voz:** elige Idioma/origen y la voz. Con "Probar voz" la escuchas. Si hay pocas voces:
   "Más voces" › instala/descarga las de Google (Español España, EE. UU., etc.).
3. **Mensajes:** activa el interruptor y concede "Acceso a notificaciones" a Lector Voz.
4. **Pantalla:** Ajustes › Accesibilidad › "Lector Voz – Leer pantalla" › activar.
   Sale un botón flotante: tócalo en cualquier app y lee la pantalla; tócalo otra vez para parar.

Si Android 13+ dice "Ajuste restringido": Ajustes › Aplicaciones › Lector Voz › ⋮ (arriba a la derecha)
› "Permitir ajustes restringidos", y vuelve a activarlo.

## Voces online (acento argentino, etc.)
1. Entra en portal.azure.com con una cuenta Microsoft (pide tarjeta al registrarte, pero el plan F0 es gratis).
2. "Crear un recurso" › busca **Voz** (Speech) › Crear. Plan de tarifa: **Free F0**. Región: West Europe.
3. Cuando se cree: "Claves y punto de conexión" › copia **CLAVE 1** y la **Ubicación/Región** (westeurope).
4. En la app: marca "Voces online de Microsoft Azure", pega la clave y la región › "Conectar y cargar voces".
5. Idioma y origen: **Español (Argentina)** › voz **Elena · mujer** (o la que prefieras) › Probar voz.

Si no hay internet o falla la clave, la app sigue leyendo con la voz del móvil.

## Notas
- Recuerda el último PDF y la página por la que ibas.
- También puedes "Compartir" un PDF o un texto desde otra app hacia Lector Voz.
- Los PDFs escaneados (imágenes) no tienen texto y no se pueden leer.
- Android no dice si una voz es de hombre o de mujer: usa "Probar voz" (y el tono para ajustarla).
