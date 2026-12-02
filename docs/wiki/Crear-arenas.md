# Crear arenas

[← Inicio](Home.md)

Necesitas el permiso `dontsplash.setup`. En el modo creador estás en creativo, puedes construir y ves marcadores que solo tú ves. El tutorial del chat te dice qué falta y tiene botones con los comandos.

## Pasos
1. `/arena create <id>`: el id usa letras, números, `-` y `_`.
2. **Inicio** del nivel 1: ponte donde empiezan los jugadores, mirando hacia el recorrido, y usa `/arena setspawn`. Los demás niveles empiezan solos en la meta del anterior.
3. **Zona** del nivel, con la **varita**: clic izquierdo en una esquina y otra vez en la opuesta. Es el área donde la criatura oye y donde caen las nubes y los murciélagos.
4. **Criatura**: clic derecho con el huevo donde debe esperar. En el agua se coloca en el fondo.
5. **Meta**: ponte en ella y usa `/arena setgoal`. Puedes poner una placa de presión encima como decoración.
6. **Plataformas** (opcional): ver [Plataformas iluminadas](Plataformas-iluminadas.md).
7. `/arena nextlevel` para cerrar el nivel y empezar el siguiente.
8. `/arena finish` guarda la arena. Si el nivel abierto está a medias, te dice qué falta.

## Herramientas del inventario
| Ítem | Uso |
|---|---|
| Varita (hacha) | Esquinas de la zona |
| Placas de presión | Decoración de las metas |
| Huevo | Lugar de la criatura |
| Palo | Plataformas verdaderas |
| Pluma | Plataformas falsas |

Se configuran en `items.yml` → `setup`.

## Editar
- `/arena edit <id>` te lleva al inicio del nivel 1 del mapa. Puedes añadir niveles al final y marcar plataformas en cualquier nivel.
- `/arena undo` quita el último nivel. `/arena cancel` sale sin guardar.
- No se puede editar una arena con partidas en curso. Mientras alguien la edita, nadie puede crear partidas en ella.

## Otros comandos
| Comando | Uso |
|---|---|
| `/arena list`, `/arena info <id>` | Ver arenas y su estado |
| `/arena tp <id>` | Ir al inicio |
| `/arena name <id> <texto>`, `/arena description <id> <texto>` | Nombre y descripción del menú |
| `/arena icon <id>` | Icono: el ítem que tengas en la mano |
| `/arena toggle <id>` | Activar o desactivar la arena |
| `/arena push on\|off` | Empujones en el nivel abierto |
| `/arena delete <id>` | Borrar (el archivo queda como `<id>.deleted`) |

## Dónde se guarda
`plugins/DontSplash/arenas/<id>.yml`: zonas, inicios, metas, criaturas, empujones y plataformas de cada nivel.
