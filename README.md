# WorldCRUD Plugin

A powerful world management utility plugin for Minecraft servers. Supports world generation, teleportation, CRUD operations, world borders, and admin debugging commands.

## Features

### 🌍 World Generation
- Supports the `NORMAL` and `SKYBLOCK_CLASSIC` world types
- World border support for creating intentionally small worlds
- Easy world creation with simple commands

### 💾 Persistent World Registry
- All worlds are tracked in a persistent `worlds.yml` registry in the plugin data folder
- Worlds created at runtime survive server restarts and auto-load at startup
- On first boot, existing on-disk worlds (including the core main/nether/end) are adopted into the registry

### 🔁 Reconnect
- `/worldcrud reconnect` reconciles the registry against what is on disk: **adopts** orphaned world
  folders (present on disk, absent from the registry), **corrects** an adopted world's type/generator
  (e.g. a skyblock world stuck as `NORMAL`), and **surfaces** missing worlds (registered but the
  folder is gone)
- Report-first and **non-destructive** — it only loads and registers, never deletes or moves files
- Detection uses `level.dat` and the layout-aware resolver (classic and Paper dimension layouts) and
  groups `<name>_nether` / `<name>_the_end` with their base world
- Worlds WorldCRUD creates carry a marker file recording their type/generator, so reconnect
  auto-detects them; for others pass the type: `/worldcrud reconnect <name> <type>`
- Missing entries are never auto-purged — `/worldcrud forget <name>` removes one deliberately

### 🌎 World Borders
- Set world borders during creation or for existing worlds
- Support for radius-based border sizing (e.g., 1000 blocks = 1000 block radius)
- Automatic center positioning at world spawn

### ✈️ Teleportation
- Instantly teleport to any loaded or generated world
- Command: `/worldcrud teleport <world_name>`
- Permission-based access control

### 🛠️ World Management (CRUD)
- Create, rename, delete, save, reset, and load worlds
- Full command suite with feedback and error handling
- Permission checks for all operations
- Custom spawn setting and entity clearing

### 📌 Sticky Logout
- Returns a player to their exact last location (world + coordinates) on next join
- Per-world configurable in `config.yml`
- Persisted write-through so a restart or crash does not lose player positions

### 🔐 Permissions
- Relies on Bukkit permission nodes; management is deferred to a permissions plugin (LuckPerms)
- `worldcrud.admin` → Full access to all commands
- `worldcrud.teleport` → Allows teleporting to registered worlds

### 🧪 Debug & Admin Tools
- `/worldcrud debug on|off` - Toggle debug logging
- `/worldcrud info <world_name>` - Get detailed world information including border info
- `/worldcrud list` - List all available worlds
- `/worldcrud version`, `/worldcrud reload`, `/worldcrud help` - Admin utilities

## Commands

| Command | Description | Permission |
|---------|-------------|------------|
| `/worldcrud create <name> [type] [size]` | Create a new world (type defaults to NORMAL) with optional border size | `worldcrud.admin` |
| `/worldcrud delete <name>` | Delete the specified world | `worldcrud.admin` |
| `/worldcrud rename <old> <new>` | Rename an existing world | `worldcrud.admin` |
| `/worldcrud teleport <name>` | Teleport to a world | `worldcrud.teleport` |
| `/worldcrud tp <name> [player]` | Teleport yourself or another player to a world | `worldcrud.teleport` |
| `/worldcrud tpall <name>` | Teleport all online players to a world | `worldcrud.admin` |
| `/worldcrud difficulty <level> [world]` | Set a world's difficulty (persisted) | `worldcrud.admin` |
| `/worldcrud setspawn <name>` | Set spawn point | `worldcrud.admin` |
| `/worldcrud reset <name>` | Reset to original state | `worldcrud.admin` |
| `/worldcrud clear <name>` | Remove entities and drops | `worldcrud.admin` |
| `/worldcrud save <name>` | Save the world state | `worldcrud.admin` |
| `/worldcrud load <name>` | Load the world | `worldcrud.admin` |
| `/worldcrud reconnect [name] [type]` | Reconcile registry with disk: adopt orphaned folders, correct types, surface missing worlds (non-destructive) | `worldcrud.admin` |
| `/worldcrud forget <name>` | Drop a missing world (folder gone) from the registry | `worldcrud.admin` |
| `/worldcrud border <name> <size>` | Set world border for existing world | `worldcrud.admin` |
| `/worldcrud sticky <enable\|disable\|status\|world>` | Manage sticky-logout behavior | `worldcrud.admin` |
| `/worldcrud playerdata <list\|player>` | Inspect stored player data | `worldcrud.admin` |
| `/worldcrud info [name]` | Get info on world (including border) | All |
| `/worldcrud list` | List all worlds | All |
| `/worldcrud help` | Show command help | All |
| `/worldcrud version` | Show plugin version | All |
| `/worldcrud reload` | Reload config | `worldcrud.admin` |
| `/worldcrud debug <on\|off>` | Toggle debug logs | `worldcrud.admin` |

Permission checks use the Bukkit permission nodes `worldcrud.admin` and `worldcrud.teleport`. WorldCRUD does not manage permissions itself — grant these nodes with a permissions plugin such as LuckPerms.

## World Types

- **NORMAL** - Standard overworld generation with all biomes
- **SKYBLOCK_CLASSIC** - A void world with a small L-shaped starter island: a dirt/grass platform with an oak tree and a starter chest

Create a classic skyblock world with:

```
/worldcrud create myisland SKYBLOCK_CLASSIC
```

An unknown world type is rejected on `create` with an error listing the valid types (no silent fallback). A missing type argument defaults to `NORMAL` — `/worldcrud create myworld` creates a NORMAL world.

## World Borders

You can set world borders in two ways:

1. **During world creation**: `/worldcrud create myworld NORMAL 1000`
2. **For existing worlds**: `/worldcrud border myworld 1000`

The size parameter represents the radius in blocks from the center. For example:
- `1000` = 1000 blocks radius (2000x2000 total area)
- `5000` = 5000 blocks radius (10000x10000 total area)

## Installation

1. Download the latest `worldcrud-1.2.0.jar` from the releases
2. Place the JAR file in your server's `plugins` folder
3. Restart your server
4. The plugin will create a default configuration file

## Configuration

Edit `plugins/WorldCRUD/config.yml`:

```yaml
debug-mode: false

# Sticky Logout Configuration
sticky-logout:
  enabled: true
  worlds:
    # Optional per-world overrides, e.g.:
    # world_nether:
    #   enabled: false
```

## Development

### Requirements
- Java 25+
- Maven 3.6+
- Paper 26.1.2+ server

### Building
```bash
# Clone the repository
git clone <repository-url>
cd worldcrud

# Build the plugin
make build

# Set up development server
make setup

# Start the server
make start

# Install and test
make test-commands
```

### Testing
```bash
# Run all tests
make test

# Test in Docker container
make docker-test

# Interactive debugging
make debug
```

### Quick Development Cycle
```bash
# Build, install, and restart server
make dev
```

## Docker Support

The plugin includes Docker support for easy testing:

```bash
# Build and test in Docker
make docker-build
make docker-test

# Or use docker-compose directly
docker-compose up -d
```

## Permissions

WorldCRUD relies on Bukkit permission nodes and defers permission management to a dedicated permissions plugin such as [LuckPerms](https://luckperms.net/). It does not store or manage permissions itself; the former in-plugin `setpermission` / `removepermission` / `listpermissions` commands have been removed. Grant the following nodes with your permissions plugin:

- `worldcrud.admin` - Full access to all commands (default: op)
- `worldcrud.teleport` - Allows teleporting to worlds (default: op)

## Sticky logout

When sticky logout is enabled, a player who quits is returned on their next join to the exact location — world and coordinates — where they logged out. It is configurable per-world in `config.yml`, and player data is persisted write-through (on quit and world change), so a restart or crash does not lose positions.

## Support

For support, bug reports, or feature requests:
- Visit: https://xpfarm.org
- Author: Carmelo Santana

## License

This project is licensed under the [GNU Affero General Public License v3.0 or later](LICENSE).
