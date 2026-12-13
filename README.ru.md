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
- Фильтры, эхо, тремоло и стереобаланс с заменой эффектов на лету.
- Пауза, перемотка и групповые команды для игроков в зоне или команде.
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

## Эффекты и управление в мультиплеере

Для общего старта нескольких треков передайте им один и тот же `startAt`
и разные ID. В примере сервер выбирает игроков в радиусе 48 блоков от
`center` (тип `Vec3`) в измерении `level` (тип `ServerLevel`).

```kotlin
val listeners = AcousticAudience.nearby(level, center, 48.0)
val group = ResourceLocation.fromNamespaceAndPath("mymod", "caves")
val start = level.gameTime + 40L
val audio = Acoustic.soundManager

val id = audio.play(sound, listeners)
    .group(group).startAt(start).loop()
    .effects(AcousticEffects.CAVE.tremolo(3f, 0.15f))
    .execute()
```

Каждый клиент ждёт указанного игрового тика. Если пакет пришёл позже,
запуск начинается сразу. На точность влияют часы клиента, доступность
источника и загрузка OGG. Автоматической коррекции рассинхронизации нет.

Следующие команды можно вызывать в разные моменты игры. Группа объединяет
звуки на стороне получателя, включая ожидающие запуска. Имя группы
не конфликтует с одноимённым ID отдельного звука.

```kotlin
audio.updateGroup(group, listeners).pause().execute()
audio.updateGroup(group, listeners).resume().execute()
audio.update(id, listeners).seek(12f).effects(AcousticEffects.RADIO).execute()
audio.update(id, listeners).rewind().clearEffects().execute()
audio.stopGroup(group, listeners).fadeOut(1.5f).execute()
```

`teamOf(player, false)` выбирает онлайн-участников команды игрока во всех
измерениях, исключая его самого. Без команды результат пуст. По умолчанию
сам игрок включён. Оба способа выбора возвращают список на момент вызова.
Сохраните его для остановки звука у тех, кто успел уйти из зоны. Новые
слушатели автоматически не подключаются. Условие `condition` проверяется
на сервере при каждом вызове `execute()` для play, update и stop.

```java
var team = AcousticAudience.teamOf(player, false);
AcousticApi.updateGroup(group, team)
    .condition(target -> target.isUnderWater())
    .effects(AcousticEffects.UNDERWATER)
    .volume(0.65F, 0.3F)
    .execute();
```

| Настройка | Действие |
| --- | --- |
| `highPass(hz)`, `lowPass(hz)` | Ослабляют низкие и высокие частоты соответственно. Диапазон 0-20 000 Гц, 0 отключает фильтр |
| `balance(value)` | От -1 (левый канал) до 1 (правый). На моно не влияет |
| `echo(seconds, mix)` | Один повтор с задержкой до 2 с. Доля задержанного сигнала от 0 до 1 |
| `tremolo(hz, depth)` | Пульсация громкости до 30 Гц с глубиной от 0 до 1 |

Методы `AcousticEffects` возвращают новый пресет. Можно начать с
`AcousticEffects.NONE`, `CAVE`, `RADIO` или `UNDERWATER`. Вызов `effects(...)`
заменяет весь пресет. Обновление без этого вызова сохраняет текущие эффекты.

`seek` принимает секунды от начала файла и ограничивает позицию текущим
фрагментом. `rewind()` возвращает к его началу. Границы и число повторов
сохраняются. Уже переданные в OpenAL данные доигрывают, поэтому перемотка
и смена эффектов слышны с задержкой примерно до 0,5 с при pitch 1.
Пауза приостанавливает переходы громкости и высоты, а также освобождает
приоритет музыки. Остановка на паузе или до запуска происходит сразу.
На клиенте доступны `AcousticClientManager.isPlaying(id)`, `isPaused(id)`
и `groupMembers(group)`.

## Воспроизведение на клиенте

Встроенный эмиттер слушателя доступен в меню. Если кодек своего эмиттера не обращается к игровым реестрам, зарегистрируйте фабрику через `AcousticClientEmitters.registerIndependent(type, factory)`. `AcousticEmitters.serialize(emitter)` подготавливает эмиттер для локального `PlayAcousticSoundPayload`. Категория громкости задаётся полем `category`.

## Отдельный 3D-источник

`AcousticSource3D` можно использовать повторно. Вызов `play3D` сводит стерео
OGG в моно перед обработкой эффектами, чтобы OpenAL позиционировал звук.
Обычный `play` сохраняет исходные каналы. Для 3D баланс каналов не действует.

```kotlin
val speaker = AcousticSource3D.at(10.0, 64.0, -4.0)
    .range(48f)
    .cone(25f, 80f, 0.15f, Vec3(0.0, 0.0, 1.0))

val id = Acoustic.soundManager.play3D(sound, speaker, players)
    .loop().fadeIn(0.4f).execute()
```

В этом примере динамик смотрит вдоль +Z. В пределах 25 градусов от оси звук идёт
с полной громкостью. Между 25 и 80 громкость плавно падает до 15%,
дальше остаётся на этом уровне. Затухание с расстоянием применяется отдельно.
Без `cone` источник излучает во всех направлениях.

```java
var engine = AcousticSource3D.follow(entity).range(64F).doppler();
AcousticApi.play3D(sound, engine, players).loop().execute();
```

- `follow(entity)` берёт направление взгляда и скорость сущности.
  `attachTo(id)` использует данные именованной точки модели.
  Через `from(emitter)` можно подключить свой эмиттер.
- Для конуса без заданной оси используется `AcousticEmitterTransform.forward`.
  Если направления нет, звук остаётся всенаправленным.
- `doppler()` учитывает движение источника и слушателя вдоль линии между ними.
  Скорость эмиттера задаётся в блоках за тик. Коэффициент от 0 до 4, по
  умолчанию эффект выключен. При коэффициенте 1 скорость звука равна 343 блокам/с.
- Запуск через `play(sound, players).source3D(speaker)` равнозначен `play3D`.
  Позже можно менять точку, привязку и радиус через `update(id, players)`.
  Формат потока и параметры конуса и Доплера определяются при запуске.
  Для перевода обычного стереотрека в 3D запустите его заново через `play3D`.

### Sound Physics Remastered

[Sound Physics Remastered](https://modrinth.com/mod/sound-physics-remastered)
устанавливается на клиент по желанию. Acoustic передаёт 3D-звук через
обычный канал Minecraft. Если мод установлен, он сам рассчитывает отражения
и приглушение стенами с учётом своих настроек. Для движущихся источников
включите в нём обновление движущихся звуков (`updateMovingSounds`).
Для асинхронных потоков Acoustic уточняет категорию и ID по каналу OpenAL
при запуске звука. Этот дополнительный обработчик рассчитан на версию
`1.21.1-1.5.5` и пропускается при отсутствии подходящего метода.
Встроенное эхо Acoustic можно оставить выключенным, чтобы избежать наложения
на реверберацию. Без стороннего мода остаются позиционирование, конус и Доплер.

## Позиционные источники

Звук можно расположить в фиксированной точке или привязать к движущейся entity:

Для позиционирования через обычный `play` используйте моно OGG.
Для стереофайлов с позиционированием используйте `play3D`.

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
