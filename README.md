# Levixray

Mod nativo de X-Ray de minerales para Minecraft Bedrock en Android ARM64. Desarrollado por **erickzgcs**.

## Características

- Botón flotante con el diamante personalizado del proyecto.
- Icono del paquete con el pico de diamante.
- X-Ray desactivado de forma predeterminada al iniciar el módulo.
- Escaneo gradual de minerales en chunks que Minecraft ya tiene cargados.
- Menú para ajustar radio, altura, rendimiento, minerales y colores.
- Caché de bloques para evitar repetir lecturas innecesarias.

El mod no genera ni solicita chunks y no envía paquetes al servidor. Úsalo en mundos propios; usar X-Ray en servidores puede infringir sus reglas y provocar sanciones.

## Compatibilidad

- **Plataforma:** Android ARM64 (arm64-v8a).
- **Cargador:** LeviLauncher / Preloader Android compatible con módulos nativos.
- **Firmas y offsets de referencia del código:** Minecraft Bedrock **1.26.71** (referencias de BedrockTools).
- Las firmas y offsets internos cambian entre versiones de Bedrock. Que el proyecto compile no garantiza que cargue o funcione en otra versión.
- No se debe anunciar compatibilidad con versiones posteriores hasta validar las firmas y probar el mod dentro del juego.

Si el módulo muestra un mensaje de firmas faltantes, no fuerces la carga: espera una actualización de firmas compatible con tu versión exacta de Bedrock.

## Instalación

1. Abre [Releases](https://github.com/erickgerardo273-dotcom/Levixray/releases).
2. Descarga **Levixray.levipack** del lanzamiento más reciente.
3. Importa el archivo con LeviLauncher o el cargador compatible de paquetes `.levipack`.
4. Activa el módulo Levixray desde el cargador y entra a un mundo.
5. El X-Ray debe iniciar apagado. Toca el botón flotante del diamante para activarlo o desactivarlo.
6. Abre el menú de configuración para elegir minerales, colores y alcance.

Si el botón no aparece o el módulo no carga, consulta el registro del cargador y confirma primero la versión exacta de Minecraft Bedrock y la arquitectura ARM64.

## Compilar con GitHub Actions

No necesitas instalar Android NDK ni Xmake en tu computadora.

1. Entra a la pestaña **Actions** de este repositorio.
2. Selecciona **Build Levixray**.
3. Pulsa **Run workflow** y confirma la rama `main`.
4. Espera a que el trabajo **build** termine en verde.
5. Abre la ejecución y descarga el artefacto **Levixray**; también se adjunta al Release configurado por el workflow.

El workflow instala Android NDK r28c y Xmake, prepara el código fuente empaquetado en el propio workflow, compila para `arm64-v8a`, genera el archivo `.levipack` y publica el artefacto.

Un push a `main` también inicia la compilación. La publicación versionada de esta entrega usa la etiqueta `v0.3.1`.

## Desarrollo y diagnóstico

- Código nativo: `xray.cpp` dentro del paquete fuente embebido en `.github/workflows/main.yml`.
- Configuración de compilación: `xmake.lua`.
- Empaquetado: `package_levipack.py`.
- Imagen del botón: diamante personalizado de erickzgcs, integrado como SVG con imagen embebida.
- Imagen del paquete: pico de diamante personalizado de erickzgcs.

Para reportar un problema incluye la versión exacta de Bedrock, versión de Android, modelo/arquitectura del dispositivo y el registro de carga relevante. No incluyas datos privados.

## Créditos

El proyecto original de Levixray es de erickzgcs. Parte de las firmas y estructuras de referencia se atribuyen en el código a BedrockTools (MIT), de RadiantByte. Consulta el encabezado de `xray.cpp` para la atribución y los detalles técnicos.
