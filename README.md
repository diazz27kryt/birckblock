# TrialVaultClick (Minecraft 26.2, Fabric)

Переписано под 26.2 по поведению BVXTrialChamber 1.7.19 (автор nikstw), без BVXCore.

- Автоклик по активному зловещему хранилищу: ключ в руке, прицел на хранилище, показан `TARGET` (тяжёлое ядро, см. `TrialVaultClient.TARGET`).
- Только одиночная игра без LAN: показанный предмет подставляется в выдачу (миксин `VaultRewardMixin`).
- На серверах работает только автоклик, лут не трогается.

Сборка: GitHub Actions (`.github/workflows/build.yml`), jar в артефактах.
Нужны: Java 25, Gradle 9.5.1, Loom 1.17, Fabric API 0.154.0+26.2.

Не проверено сборкой: имена классов в Mojang-маппингах и цель миксина
(`VaultBlockEntity.Server.tryInsertKey` / `resolveItemsToEject`). Если Actions
ругнётся на import, поправить его; если игра упадёт на миксине, имя метода в логе.
