# Instalación

[← Inicio](Home.md)

## Requisitos
- **Paper, Purpur o Folia**, de **1.21.4 a 26.x**.
- **Java 21** o superior.
- Opcionales: **Vault** (economía), **PlaceholderAPI** (placeholders en otros plugins) y **Citizens** (NPCs en servidores anteriores a 1.21.9; desde 1.21.9 se usa el maniquí del juego base).

## Primer arranque
1. Copia `DontSplash-1.0.0.jar` en `plugins/` y arranca el servidor.
2. Se crea `plugins/DontSplash/` con la configuración repartida por temas (ver [Configuración](Configuracion.md)).
3. Entra al juego y marca los dos lugares fijos:
   - `/ds setlobby` donde estás: el lobby.
   - `/ds setwaiting` donde estás: la sala de espera de las partidas.
4. Crea tu primera arena con `/arena create <id>` (ver [Crear arenas](Crear-arenas.md)).
5. Si los jugadores entran desde otras redes o equipos, revisa el [Pack de recursos](Pack-de-recursos.md).

## Idioma
`config.yml` → `language: en` o `es`. Para traducirlo a otro idioma copia `lang/es.yml` como `lang/fr.yml`, tradúcelo y pon `language: fr`.

## Actualizar
Reemplaza el jar. Las opciones nuevas se añaden solas a tus archivos y los valores que cambiaste nunca se tocan. Un archivo con YAML roto se guarda como `<nombre>.broken-<fecha>.yml` y se crea uno nuevo.

## Mundos
Con `server.lock-world-rules` los mundos del lobby y de las arenas no tienen ciclo de día, clima, mobs naturales ni mensajes de logros. El Nether y el End se pueden desactivar por completo (`disable-nether`, `disable-end`).
