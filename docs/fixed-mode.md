# Fixed Mode / 固定模式

Fixed Mode is a per-player, server-authoritative toggle, bound to `H` by default and rebindable.
Toggling sends a short action-bar status message; no permanent HUD or slot badge is drawn.

固定模式是玩家级、服务端权威的开关，默认按键 `H`，可改键。开启/关闭仅显示短暂 Action Bar 提示，不绘制常驻 HUD 或槽位标记。

## Behaviour / 行为

- While enabled, Superbia equipment in the player's hotbar (0–8), offhand and armour slots is locked to its current slot, including qualifying equipment that enters later.
- While enabled, item cooldowns for carried Superbia equipment (the `superbia:anti_disarm` tag) are cleared on the server each tick.
- Existing `superbia:anti_disarm` drop protection remains active independently.
- Locked equipment is normally used in place; durability and component changes are allowed. Committed death drops and `/clear` remain available. Operators can disable the mode with `/superbia fixed off <targets>`.

## Protection boundary / 防护边界

Fixed Mode protects normal gameplay and common mod API paths: container clicks and slot changes, `Inventory`/`Player` `setItem`/`remove`/`add`/`drop`/`clear`, direct equipment slot writes, right-click equipment swaps, and best-effort direct `NonNullList.set/remove/add` calls on server player inventory lists.

固定模式保护常规玩法及常见模组 API 路径，并对服务端玩家物品栏的 `NonNullList.set/remove/add` 直写提供尽力而为的底层拦截。

It does **not** guarantee protection against runtime bytecode rewriting agents (for example Instrumentation retransformers), reflection or `Unsafe` writes to backing storage, native code, operators explicitly editing NBT or clearing inventory, or arbitrary in-place `ItemStack` destruction. Death is an intentional exception. It does not block attacks, damage or harmful effects themselves; it only locks qualifying equipment slots.

固定模式**不保证**对抗运行时字节码改写 Agent、反射/`Unsafe` 直接改底层存储、原生代码、OP 显式编辑 NBT 或清空背包，也不阻止第三方原地销毁 `ItemStack`。死亡是明确的放行例外。它不阻止攻击或伤害效果本身，只锁定合资格的装备槽位。
