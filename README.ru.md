# Acoustic

<div align="center">
<img width="400" height="400" alt="Acoustic-Icon" src="https://github.com/user-attachments/assets/d64c54db-4944-4506-b7b3-da10e444d6ce" />
</div>

Серверное управление воспроизведением аудио для NeoForge-модов.

Acoustic позволяет серверному моду запускать, останавливать и обновлять
пользовательские OGG-звуки у выбранных клиентов. Мод подходит для эмбиента,
скриптовой музыки, тем боссов, событий и других сценариев, где возможностей
vanilla `sounds.json` недостаточно.

## Возможности

- Серверный API для адресного воспроизведения звуков.
- Прямой стриминг OGG из assets мода.
- Количество повторов, бесконечные циклы, начальное и конечное смещение.
- Fade in, fade out, изменение громкости и pitch во время воспроизведения.
- Непрерывные позиционные звуки для точек мира, entity и attachment.
- Расширяемые emitter-типы для моделей, костей и сторонних рендер-библиотек.
- Условия для игроков, которые вычисляются на сервере перед отправкой пакетов.
- Музыкальный арбитраж для эксклюзивных треков, которые могут затухать или
  блокировать vanilla music.
- Kotlin DSL и удобный для Java API.

## Требования

- Minecraft `1.21.1`
- NeoForge `21.1.x`
- Kotlin for Forge `5.9+`

Acoustic является библиотечным модом. Сам по себе он не добавляет игровой
контент; он предоставляет API для других модов и серверной логики.

## Расположение ресурсов

Аудиофайлы нужно размещать по стандартной схеме Minecraft resource location:

```text
src/main/resources/assets/<namespace>/sounds/<path>.ogg
```

Например, ресурс:

```text
src/main/resources/assets/mymod/sounds/ambient/cave.ogg
```

запускается так:

```kotlin
ResourceLocation.fromNamespaceAndPath("mymod", "ambient/cave")
```

## Пример на Kotlin

```kotlin
val sound = ResourceLocation.fromNamespaceAndPath("mymod", "ambient/cave")

val instanceId = Acoustic.soundManager
    .play(sound, players)
    .loop()
    .fadeIn(2f)
    .fadeOut(3f)
    .volume(0.8f)
    .condition { player -> player.isUnderWater }
    .execute()

Acoustic.soundManager
    .update(instanceId, players)
    .volume(0.4f, transition = 1.5f)
    .pitch(0.8f, transition = 0.25f)
    .execute()

Acoustic.soundManager
    .stop(instanceId, players)
    .fadeOut(2f)
    .execute()
```

## Пример на Java

```java
ResourceLocation sound = ResourceLocation.fromNamespaceAndPath("mymod", "ambient/cave");

String instanceId = AcousticApi.play(sound, player)
        .loop()
        .fadeIn(2.0F)
        .fadeOut(3.0F)
        .volume(0.8F)
        .condition(target -> target.isUnderWater())
        .execute();

AcousticApi.update(instanceId, player)
        .volume(0.4F, 1.5F)
        .pitch(0.8F, 0.25F)
        .execute();

AcousticApi.stop(instanceId, player)
        .fadeOut(2.0F)
        .execute();
```

## Управление воспроизведением

- `category(SoundSource.PLAYERS)` выбирает категорию громкости Minecraft. По умолчанию используется `MASTER`.
- `loop()` повторяет бесконечно.
- `loop(1)` воспроизводит один раз.
- `loop(N)` воспроизводит ровно `N` раз.
- `start(seconds)` начинает воспроизведение внутри файла.
- `end(seconds)` завершает воспроизведение на смещении файла; отрицательное
  значение означает конец файла.
- `fadeIn(seconds)` и `fadeOut(seconds)` применяются к активному сегменту.
- `fadeIn(seconds, repeatOnLoop = false)` применяет fade-in только на первом
  цикле loop; `fadeOut(seconds, repeatOnLoop = false)` применяет fade-out
  только на последнем цикле.
- `exclusive()` включает участие в музыкальном арбитраже и блокирует vanilla
  music до завершения или остановки звука.
- `priority(value)` позволяет Acoustic-трекам с большим приоритетом вытеснять
  управляемые треки с меньшим приоритетом.

## Воспроизведение на клиенте

Встроенный эмиттер слушателя доступен в меню. Если кодек своего эмиттера не обращается к игровым реестрам, зарегистрируйте фабрику через `AcousticClientEmitters.registerIndependent(type, factory)`. `AcousticEmitters.serialize(emitter)` подготавливает эмиттер для локального `PlayAcousticSoundPayload`. Категория громкости задаётся полем `category`.

## Позиционные источники

Звук можно расположить в фиксированной точке или привязать к движущейся entity:

OpenAL позиционирует только mono-источники. Для любого звука, который может
стать позиционным, используйте mono OGG; stereo OGG подходит для воспроизведения
относительно слушателя.

```kotlin
Acoustic.soundManager
    .play(sound, players)
    .at(10.0, 64.0, -4.0)
    .range(48f)
    .execute()

Acoustic.soundManager
    .play(sound, players)
    .follow(entity, AcousticEntityAnchor.CENTER)
    .range(32f)
    .execute()
```

Поддерживаются и стандартные точки `EntityAttachment`:

```kotlin
Acoustic.soundManager
    .play(sound, players)
    .attachTo(entity, EntityAttachment.NAME_TAG)
    .execute()
```

Источник активного звука можно заменить без перезапуска OGG-потока:

```kotlin
Acoustic.soundManager
    .update(instanceId, players)
    .follow(otherEntity)
    .execute()
```

## Attachment моделей и костей

Рендереры, которые уже вычисляют мировую позицию кости, могут публиковать её
через push API. ID должен одинаково формироваться на сервере и клиенте.

```kotlin
val attachmentId = ResourceLocation.fromNamespaceAndPath(
    "mymod",
    "entity/$entityUuid/bone/engine",
)

// Клиент: handle живёт столько же, сколько модель или другой владелец точки.
val handle = AcousticClientAttachments.register(attachmentId)
handle.update(boneWorldPosition)

// Сервер: воспроизведение следует за опубликованной точкой.
Acoustic.soundManager
    .play(sound, players)
    .attachTo(AcousticAttachments.named(attachmentId))
    .sourceTimeout(5f)
    .execute()

// Клиент: при окончательном удалении владельца.
handle.close()
```

`markTemporarilyUnavailable()` сообщает, что модель временно не вычислялась,
например из-за culling. Уже запущенный звук сохранит последнюю позицию и не
прервётся. До первого появления attachment начало аудио и его timeline ожидают;
`sourceTimeout(0f)` отключает ограничение ожидания.

Если push API недостаточно, интеграция может создать собственный
`AcousticEmitterType<T>` с `Codec<T>` и зарегистрировать на клиенте фабрику через
`AcousticClientEmitters.register(type, factory)`. Tracker возвращает состояния
`Relative`, `Available`, `Pending`, `TemporarilyUnavailable` или `Removed`, поэтому
Acoustic не требует прямой зависимости от конкретной библиотеки моделей.

## Сборка

Используй встроенный Gradle wrapper:

```powershell
.\gradlew.bat build
```

Готовый jar будет создан в `build/libs`.
