# Levixray

Mod nativo de X-Ray para Minecraft Bedrock en Android (ARM64), desarrollado por erickzgcs.

## Estado del proyecto

- Paquete: `Levixray.levipack`
- Versión de trabajo: 0.3.0
- Compilación: GitHub Actions
- Plataforma objetivo: Android ARM64
- El X-Ray debe iniciar desactivado al cargar el módulo. El usuario lo activa desde el control flotante.

## Funciones

- Visualización de minerales en chunks ya cargados.
- Control flotante para activar o desactivar el X-Ray.
- Menú y configuración del escaneo.
- Caché de bloques para reducir lecturas repetidas.

La compatibilidad depende de la versión de Minecraft Bedrock y de las firmas internas que exponga esa compilación. No se debe asumir compatibilidad con una versión nueva hasta probarla dentro del juego.

## Compilar

1. Abre la pestaña **Actions** del repositorio.
2. Ejecuta **Build Levixray** con **Run workflow**, o realiza un push a `main`.
3. Espera a que termine el trabajo `build`.
4. Descarga `Levixray.levipack` desde los artefactos de la ejecución o desde **Releases**.

El workflow instala Android NDK r28c y Xmake, compila para `arm64-v8a`, empaqueta el resultado y lo adjunta al lanzamiento.

## Instalación y diagnóstico

1. Descarga el archivo `.levipack` desde Releases.
2. Impórtalo con el cargador compatible con paquetes Levi.
3. Inicia Minecraft Bedrock y revisa el registro del cargador si el módulo no aparece.
4. Si el juego se actualizó y el mod no carga, comprueba primero la compatibilidad de las firmas nativas antes de cambiar el radio de escaneo.

## Recursos visuales

Los recursos del botón flotante y del icono del paquete se mantienen separados: el botón se muestra dentro del juego y el icono identifica el paquete en el cargador.

## Reportar problemas

Al abrir un issue incluye la versión exacta de Minecraft Bedrock, versión de Android, versión de Levixray y el registro de carga relevante. No publiques datos privados ni archivos de cuenta.
