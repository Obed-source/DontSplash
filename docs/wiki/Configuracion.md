# Configuración

[← Inicio](Home.md)

La configuración está repartida por temas en `plugins/DontSplash/`. Las opciones nuevas se añaden solas al actualizar y tus valores nunca se reemplazan. `/ds reload` vuelve a leer todo; las partidas en curso conservan su configuración.

| Archivo | Contiene |
|---|---|
| `config.yml` | Idioma, IP mostrada, funciones activas, almacenamiento, reglas de mundos, partidas, Bungee y pack de recursos |
| `lobby.yml` | Lobby, sala de espera y reglas del lobby |
| `game.yml` | Jugador, dificultades, criatura, miedo, peligros, nubes, murciélagos, música, plataformas y empujones |
| `items.yml` | Ítems del lobby, la sala de espera, la partida, los espectadores y el creador |
| `effects.yml` | Títulos, sonidos y cuenta atrás |
| `chat.yml` | Mensajes de entrada y salida, y formatos de chat |
| `tablist.yml` | Cabecera, pie y grupos de prefijos |
| `scoreboards.yml` | Marcadores laterales |
| `holograms.yml` | Hologramas y tops |
| `npcs.yml` | NPCs |
| `menus.yml` | Diseño de los menús |
| `cosmetics.yml` | Estelas, proyectiles y brillos |
| `shop.yml` | Tienda de extras |
| `economy.yml` | Monedas y Vault |
| `rewards.yml` | Recompensas e hitos |
| `lang/<idioma>.yml` | Todos los textos |
| `arenas/<id>.yml` | Cada arena |

## Secciones libres
Las listas que son tuyas (dificultades, peligros, ítems de la tienda, cosméticos, hologramas, NPCs y grupos) no se rellenan al actualizar: lo que borras no vuelve.

## Funciones (`config.yml` → `features`)
Puedes apagar por separado los mensajes de entrada y salida, el chat, la tablist, el marcador, los ítems al entrar y los cosméticos.
