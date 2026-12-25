# Изменения RYSIndex

Подробности разработки в `06-dev-log.md`. До версии 0.3.0 мод назывался RYScope.

## 0.3.35 (25.12.2026)

* Дерево и темп видят рецепты машин, которым не нужны предметы и жидкости: хватает вращения, энергии или другой силы. В строке дерева написано, сколько вращения и энергии нужно машине.
* У жидкости слив из ведра и ячейки стоит после настоящих рецептов, и в карточке, и в дереве.
* EN: The tree and the rate window see recipes of machines that take no items or fluids and run on rotation, energy or another power. The tree row says how much rotation and energy the machine needs.
* EN: For a fluid, emptying a bucket or a cell comes after the real recipes, on the card and in the tree.

## 0.3.34 (25.12.2026)

* Дерево предмета, у которого есть цель, открывается с её количеством. Раньше цель ×16 показывалась как ×1, и «Обновить цель» снижало её до одного.
* Темп: у высекателя AE2 и машин Mekanism (дробитель, обогатитель, плавильня, пилорама и другие) время и энергия теперь известны. Счёт идёт для станции без улучшений, свой темп можно поставить поверх.
* Темп: если время станций неизвестно, это сказано у числа машин: «2 и ещё 4 без времени».
* У «Последовательной сборки» в темпе есть значок.
* EN: The tree of an item that has a goal opens with the goal's amount. Before, a goal of 16 was shown as 1, and "Update goal" lowered it to one.
* EN: Rate: the AE2 inscriber and Mekanism machines (crusher, enrichment chamber, smelter, sawmill and others) now have a time and energy use. They are counted without upgrades, and you can set your own rate on top.
* EN: Rate: if the time of some stations is unknown, the machine count says so: "2 and 4 more with no time". Sequenced assembly has its icon.

## 0.3.33 (25.12.2026)

* Строка «не хватает» под рецептом показывает, сколько штук нужно ещё: у рецептов машин, где в ячейке лежит сразу несколько, стояло «×1».
* EN: The "missing" line under a recipe shows how many more you need: for machine recipes with several items in one slot it said "×1".

## 0.3.32 (25.12.2026)

* Из файла мода убраны вспомогательные классы автотеста. В игре ничего не меняется.
* EN: Helper classes of the automated tests are gone from the mod file. Nothing changes in the game.

## 0.3.31 (25.12.2026)

* Перенос игрока на новый UUID (`/rys player move`, нужен RYSCore 1.34.0): стадии, выданные командой, переезжают вместе с игроком.
* EN: Moving a player to a new UUID (`/rys player move`, needs RYSCore 1.34.0) carries the stages granted by command.

## 0.3.30 (25.12.2026)

* «+» и быстрый крафт больше не кладут в сетку зачарованные и названные предметы. Если остались только такие, подсказка скажет об этом: положи их сам. Повреждённые и заряженные берутся, только когда нет чистых.
* В столе кузнеца зачарованный предмет по-прежнему ставится сам: чары остаются на нём.
* Закладки, цели и настройки целы, даже если во время записи кончилось место на диске.
* EN: "+" and quick craft no longer put enchanted or named items into the grid. If only those are left, the hint says so: put them in yourself. Damaged and charged items are taken only when there are no clean ones.
* EN: The smithing table still takes an enchanted item by itself: it keeps its enchantments.
* EN: Bookmarks, goals and settings stay intact even if the disk runs out of space while saving.

## 0.3.29 (24.12.2026)

* Дерево: если годится любая порода дерева, берётся та, что у тебя есть, а без неё дуб. Раньше путь мог вести через акацию.
* Дерево: кожа теперь добыча с коров, а не четыре кроличьи шкурки. Лежат шкурки в рюкзаке, дерево предложит их.
* EN: Tree: when any wood fits, it takes the one you have, and oak if you have none. Before, the way could lead through acacia.
* EN: Tree: leather now comes from cows, not from four rabbit hides. With hides in your backpack the tree still offers them.

## 0.3.28 (24.12.2026)

* «Все цели» и большие деревья всегда досчитываются: счётчик загрузки больше не застывает на слабом компьютере.
* Закладки, цели, рецепты по умолчанию, станции и настройки переживают выключение питания во время записи. Если файл всё же не прочитался, он остаётся рядом с хвостом `.broken`.
* «Темп»: шаг на верстаке подписан серым «вручную». Оранжевая пометка «задать время» стоит только там, где мод не сказал время рецепта: щёлкни по строке и поставь темп.
* В строке «Темпа» станция названа один раз, а число непосчитанных шагов стоит внизу «Итога» одной строкой.
* Дерево: сырьё серое, оранжевым только то, что надо сделать. Рядом сначала блок, из которого оно выпадает, потом моб; сундук назван, только если другого пути нет.
* Сундуки, рыбалка и раскопки самой игры называются по-русски: «Деревня (оружейник)», «Древний город».
* Нижняя строка списка в дереве видна целиком, а полоска справа показывает, где ты в списке.
* EN: "All goals" and big trees always finish: the loading counter no longer freezes on a slow computer.
* EN: Bookmarks, goals, default recipes, stations and settings survive a power cut while they are being saved. A file that still can't be read is kept next to it as `.broken`.
* EN: Rate window: a crafting table step says "by hand" in gray. The orange "set time" mark appears only where the mod gives no recipe time: click the row and set the rate.
* EN: A row of the Rate window names its station once, and the number of steps not counted is one line at the bottom of the Summary.
* EN: Tree: raw materials are gray, orange is left for things you need to do. The block a material drops from comes first, then the mob; a chest is named only when there is no other way.
* EN: The game's own chests, fishing and archaeology have readable names: "Village (weaponsmith)", "Ancient City".
* EN: The last row of the tree list is shown whole, and a bar on the right shows where you are in the list.

## 0.3.27 (24.12.2026)

* Окно рецептов становится шире, если этого просят широкие рецепты: имена на карточках машин больше не задевают соседние слоты.
* EN: The recipe window grows wider for wide recipes, so names on machine cards no longer touch the next slot.

## 0.3.26 (24.12.2026)

* Дерево считает машины с потоком теми же числами, что «Темп»: на 4 поташа нужно 8 золы и 1 000 мБ воды.
* У жидкостей в дереве подписаны миллибакеты, и подсказка показывает нужный объём.
* Предмет больше не делается из самого себя: слиток в рюкзаке не превращает путь «слиток, пыль, слиток» в кратчайший, а «Сравнить» не обещает, что так можно сделать сейчас.
* Если всё нужное уже в рюкзаке и не хватает только станции, такой рецепт идёт раньше длинной подготовки: железный стержень прокатывают из слитка. Рецепт с формой, которую ещё надо сделать, тоже уступает рецепту без неё.
* Пресс-форма, пресс высекателя, катализатор и молот нужны одни на весь заказ. «Темп» не пишет их расход в минуту, а показывает на вкладке «Шаг» в строке «Нужно один раз».
* Необязательная присадка машины не считается нехваткой.
* В «Темпе» пометка «темп не задан» не налезает на соседнюю колонку.
* EN: The tree counts flow machines with the same numbers as the Rate window: 4 potash take 8 ash and 1,000 mB of water. Fluids are labelled in mB, and the tooltip shows the needed volume. An item is no longer made from itself: an ingot in the backpack does not turn "ingot, dust, ingot" into the shortest way, and Compare does not promise you can do it now. When everything needed is already in the backpack and only the station is missing, that recipe goes before a long preparation: an iron rod is rolled from an ingot. A recipe with a mold you have yet to make also gives way to one without it. A press mold, an inscriber press, a catalyst or a hammer is needed once for the whole order; the Rate window no longer lists it per minute and shows it on the Step tab under "Needed once". An optional machine additive is not reported as missing. The "no rate set" note no longer overlaps the next column.

## 0.3.25 (24.12.2026)

* Дерево крафта ведёт к тому, что добывают в мире. Андезит, диорит, булыжник, песок, бревно, кварц, уголь и редстоун теперь сырьё, и рядом написано, из какого блока они выпадают.
* Простой путь впереди. Печь не уступает машине, которую ещё надо построить, а среди таких машин первой идёт та, где хватит ступени ниже.
* Жидкость больше не берётся из ведра, цистерны и творческого бака: в дереве и в «Темпе» стоит способ, которым её делают.
* Если ресурс выходит только попутно с другим, он остаётся сырьём с пометкой «попутно» и названием машины.
* Железный слиток получают из руды, а не с зомби. Пыль, которую дробят из этого же слитка, способом его получить не считается.
* Топор или молот в рецепте нужен один на весь заказ.
* «Темп» пишет имя машины без слова «Контроллер», а ступень показывает один раз.
* «Темп» верно считает рецепты, где жидкости или предметов нужно много за раз: отливке требуется 1800 мБ стали, а не 1.
* Длинные описания в подсказках переносятся на новую строку: подсказка не шире трети экрана.
* Любой способ по-прежнему можно выбрать стрелками.
* EN: The craft tree leads to what you gather in the world: andesite, diorite, cobblestone, sand, logs, quartz, coal and redstone are raw materials now, with the block they drop from. Simple ways come first: a furnace no longer loses to a machine you have yet to build, and of such machines the one that needs the lowest stage goes first. Fluids are no longer taken from buckets, tanks or the creative tank; the tree and the Rate window show how the fluid is made. A resource that only comes out along with another one stays raw with a "by-product of" note and the machine name. Iron ingots come from ore, not from zombies, and dust crushed from the same ingot is no longer a way to get it. One axe or hammer is enough for the whole order. The Rate window shows the machine name without "Controller" and the stage only once, and counts recipes that take a lot of a fluid or item at a time correctly: a casting needs 1800 mB of steel, not 1. Long descriptions in tooltips wrap: a tooltip is at most a third of the screen wide. Any method can still be picked with the arrows.

## 0.3.24 (24.12.2026)

* Мод открыл список рецептов в своём порядке: порядок остаётся как есть. Щёлкнул по стрелке машины, и первым стоит то, что она делает сейчас.
* EN: When another mod opens a list of recipes, its order is kept. Click the arrow of a machine and the first recipe is what it makes right now.

## 0.3.23 (24.12.2026)

* Вкладки «План» больше нет, число машин считает «Темп»: та же цепочка, но с темпом в минуту, час или секунду, ступенями машин, модулями, тем, что возить снаружи, и отходами.
* «Темп» из дерева и из сравнения открывается с рецептами, которые выбраны в дереве.
* Цели, закреплённые раньше из «Плана», остаются на доске.
* EN: The Plan tab is gone, the Rate window counts the machines: the same chain with a rate per minute, hour or second, machine stages, modules, what to bring from outside and waste. Opened from the tree or from Compare, it uses the recipes picked in the tree. Goals pinned earlier from the Plan stay on the board.

## 0.3.22 (24.12.2026)

* Индекс знает, какие машины RYSMachines построила твоя команда. Построенная машина считается станцией, которая у тебя есть: дерево крафта берёт её процессы само, на рейке способов она с пометкой «Станция есть».
* У машины, которой ещё нет, в дереве короткая ссылка «сначала построить»: клик открывает её постройку на нужной ступени. Если процесс открыт выше твоей ступени, ссылка говорит, до какой достроить.
* «Темп» открывает шаг на ступени твоей машины и пишет «у тебя: II». Ступень, которую ты выбрал сам, главнее и сохраняется; вариант «мои» у общей ступени возвращает построенные.
* Доски в дереве делаются из бревна, палки из досок. Раньше они оставались сырьём, даже если бревно лежало в рюкзаке.
* Нужен RYSCore 1.32.0 или новее.
* EN: The index knows which RYSMachines machines your team has built. A built machine counts as a station you have: the craft tree picks its processes by itself, and the method rail says "You have the station". A machine you have not built yet gets a short "build it first" link in the tree that opens its structure at the stage you need. The rate calculator opens a step at the stage of your machine and says "you have: II"; a stage you pick yourself wins and is saved, and "mine" in the shared stage switch brings the built ones back. Planks in the tree are made from logs and sticks from planks; they used to stay raw even with a log in your backpack. Requires RYSCore 1.32.0 or newer.

## 0.3.21 (24.12.2026)

* Дерево крафта, план и калькулятор темпа берут самородок из слитка, а не из переплавки кирки. Переработка инструментов, брони и других изделий обратно в сырьё предлагается сама, только если другого пути нет. В списке способов она осталась, выбрать её можно стрелками.
* Если блок или тюк уже лежит в рюкзаке и его хватает на всё нужное, а другого своего способа у предмета нет, дерево разберёт его.
* EN: The craft tree, the plan and the rate calculator take a nugget from an ingot instead of melting a pickaxe. Turning tools, armor and other finished items back into materials is picked automatically only when there is no other way. It stays in the list of methods and can be chosen with the arrows. If a block or bale in your backpack covers the whole need and the item has no other method of its own, the tree unpacks it.

## 0.3.20 (24.12.2026)

* Тексты обращаются к тебе на «ты», как остальные моды семьи.
* Id предмета и рецепта видны только с расширенными подсказками игры (F3+H): в шапке карточки, под рецептом и в линзе. Ctrl+C копирует id и без них: наведи на рецепт, на предмет или на название в шапке.
* Фильтр «Доступно» теперь «Могу сделать».
* О том, что закреплённая цель видна на экране, мод говорит один раз. Снятая цель и закладка на рецепт видны сами, без уведомлений.
* Счёт везде одинаковый: «2/3» на карточках и «2 из 3» в строках. Нужен RYSCore 1.31.1 или новее.
* EN: Item and recipe ids show only with advanced tooltips (F3+H): in the card header, under recipes and in the lens. Ctrl+C copies the id without them too: point at a recipe, an item or the title in the header. The "Available" filter is now "Can craft". The notice that a pinned goal is shown on screen appears once; removing a goal and bookmarking a recipe no longer send notices. Counts look the same everywhere: "2/3" on cards and "2 of 3" in lines. Requires RYSCore 1.31.1 or newer.

## 0.3.19 (24.12.2026)

* Закреплённое везде называется целью: настройка «Вид целей» и карточка «Все цели» вместо «стикера».
* EN: Pinned recipes are called goals everywhere: "Goals view" and the "All goals" card instead of "sticker".

## 0.3.18 (24.12.2026)

* Клавиша инвентаря (E) во всех окнах делает то же, что Esc: в карточке рецепта сначала закрывает раскрытый список упоминаний, в калькуляторе темпа раскрытый список, потом само окно. Если её держать, окна не закрываются одно за другим. Работает и инвентарь на кнопке мыши. Нужен RYSCore 1.29.0 или новее.
* EN: The inventory key (E) does the same as Esc in every window: in the recipe card it first closes the open mentions list, in the rate calculator an open dropdown, then the window. Holding it no longer closes windows one after another. The inventory bound to a mouse button works too. Requires RYSCore 1.29.0 or newer.

## 0.3.17 (07.12.2026)

* Кнопка «+» работает с терминалами, у которых свой перенос рецептов, например с терминалом хранилища Integrated Terminals: предметы берутся из сети, а не только из твоего инвентаря. Если всё для рецепта есть, об этом говорит строка под рецептом, и ячейки не краснеют зря.
* EN: The "+" button works with terminals that have their own recipe transfer, such as the Integrated Terminals storage terminal: items come from the network, not only from your inventory. When everything for the recipe is there, the line under the recipe says so and slots no longer turn red for nothing.

## 0.3.16 (05.12.2026)

* Калькулятор темпа: кнопки целей в шапке берут не только цели сборки, но и готовые темпы рецептов, которые тратят этот предмет или жидкость. У цели с нормой RYSMachines это «Удержание» (норма) и «Рывок» (сколько цель берёт на полном рывке): за два щелчка видно, сколько машин строить под каждый режим. Нужен RYSCore 1.26.0 или новее.
* EN: Rate calculator: the goal buttons in the header now include ready rates of recipes that consume this item or fluid, not only pack goals. For a RYSMachines goal with a norm these are "Hold" (the norm) and "Surge" (what the goal takes at full surge), so two clicks show how many machines each mode needs. Requires RYSCore 1.26.0 or newer.

## 0.3.15 (05.12.2026)

* Калькулятор темпа: новое окно рядом с «Планом» (вкладка «Темп» в дереве крафта, планировщике и сравнении). Задаёте темп выхода в минуту, час или секунду, окно показывает дерево процессов с темпом каждого шага, нужное число машин, их загрузку, вращение и энергию, сырьё снаружи, контуры побочных выходов и отходы. Для каждого шага можно выбрать рецепт, ступень, модули и присадки машины, задать темп вручную рецептам без времени или отметить «беру готовым». Вкладка «Отчёт» копирует таблицу или пишет её в `config/rysindex/reports` (`.md` и `.json`). Сборка может дать готовые цели и темп рецептов файлами `rysindex_rates` (см. `09-data-formats.md`). Машины RYSMachines видны со своими ступенями и модулями. Нужен RYSCore 1.25.0 или новее.
* EN: Rate calculator: a new window next to the planner (a "Rate" tab in the craft tree, planner and compare). Set an output rate per minute, hour or second, and the window shows the process tree with each step's rate, the number of machines, their load, rotation and energy, raw inputs, byproduct loops and waste. Each step lets you pick the recipe, machine stage, modules and boosts, set a manual rate for recipes without time, or mark it "bring ready". The "Report" tab copies the table or writes it to `config/rysindex/reports` (`.md` and `.json`). Packs can provide ready goals and recipe rates with `rysindex_rates` files. RYSMachines machines show their stages and modules. Requires RYSCore 1.25.0 or newer.

## 0.3.14 (05.12.2026)

* Страницы справки без предмета, «понятия»: файл справки с полем `concept` становится отдельной записью списка со своим значком. Поиск находит его по названию и словам страницы, щелчок открывает справку, ссылка `[[help:id]]` на другой странице ведёт к нему. Книга и другие моды открывают понятие по id через ядро (`HelpPages`). Нужен RYSCore 1.24.0 или новее.
* EN: Help pages without an item ("concepts"): a help file with a `concept` field becomes its own entry in the list with its own icon. Search finds it by title and page keywords, a click opens the page, a `[[help:id]]` link on another page leads to it. The quest book and other mods open a concept by id through the core (`HelpPages`). Requires RYSCore 1.24.0 or newer.

## 0.3.13 (04.12.2026)

* Постройка машин RYSMachines показывается так же, как превью Modular Machinery: объёмная модель, которую можно вращать, приближать и смотреть по слоям, варианты блока сменяются по кругу, под ней материалы, справа над моделью ступень. Для этого нужен RYSCore 1.22.0 или новее.
* EN: RYSMachines structures are shown like Modular Machinery previews: a 3D model you can rotate, zoom and view layer by layer, block variants cycle, materials below, the stage is named above the model. Requires RYSCore 1.22.0 or newer.

## 0.3.12 (02.12.2026)

* Ядро RYSCore больше не вложено в jar мода: теперь это отдельный обязательный мод-библиотека. Положите jar RYSCore (1.18.0 или новее) в `mods` рядом с модом; без него NeoForge при запуске сообщит, что не хватает RYSCore. Больше ничего не менялось.
* EN: The core library is now a separate required mod: RYSCore is no longer bundled in this jar. Put RYSCore (1.18.0 or newer) into `mods` next to this mod; without it NeoForge stops at launch and names the missing mod. Nothing else changed.

## 0.3.11 (24.11.2026)

* Подписи клавиш в подсказках (линза, поиск, закладки, список) не зависят от раскладки клавиатуры: при русской раскладке вместо «[К] рецепты» и «Ctrl+А» снова «[R]» и «Ctrl+F». Буквы и цифры берутся по латинскому имени клавиши, знаки из перевода игры, модификаторы и кнопки мыши как раньше.
* EN: Key labels in hints (lens, search, bookmarks, list) no longer depend on the keyboard layout: with a Russian layout they read "[R]" and "Ctrl+F" again instead of Cyrillic letters.

## 0.3.10 (24.11.2026)

* Код автотеста больше не входит в jar мода: он лежит в отдельном jar с классификатором `autotest`, который берёт только проверочный запуск `prodtest`. Игроку ничего не меняется, jar стал меньше (1,46 МБ).
* EN: The autotest code is no longer part of the mod jar; it lives in a separate `-autotest` jar used only by the test run. Nothing changes for players.

## 0.3.9 (24.11.2026)

* JEI больше не вложен в jar: теперь это обычная обязательная зависимость, его нужно поставить отдельно (19.42 или новее). Без JEI загрузчик NeoForge при запуске клиента сообщает, что нужен JEI. Серверу JEI не нужен. Jar стал меньше: 1,6 МБ вместо 5,9.
* EN: JEI is now a regular required dependency instead of being bundled (19.42 or newer). Without JEI the NeoForge loader tells the player it is missing when the client starts. The server does not need JEI.

## 0.3.8 (24.11.2026)

* Ядро RYSCore 1.18.0: в теме Vanilla Refined подсказки светлые, в цвет окна, вместо почти чёрных с фиолетовой рамкой; у переключателей с вариантами («Тема», «Размер интерфейса») выбранный вариант стоит с равным отступом со всех сторон на любом масштабе.
* Рейка способов слева в теме Vanilla Refined нарисована закладками у разделителя, как вкладки шапки книги: неактивная серая со светлой кромкой, активная цвета окна и сливается с карточкой; без чёрных рамок, станция, которой нет, бледнеет, а не темнеет до чёрного. Кнопки «звезда» и «закрыть» и плашка значка в шапке в ванильном виде. Недоступная вкладка («Источники» без источников) читается.
* EN: RYSCore 1.18.0: tooltips in the Vanilla Refined theme are light, in the window's colours, instead of near-black with a purple border; the selected option of a segmented switch ("Theme", "Interface size") sits with an equal inset on all sides at any scale. The method rail on the left in Vanilla Refined is drawn as bookmarks at the divider, like the book's header tabs: the inactive grey with a light edge, the active in the window colour, merged with the card; no black outlines, and a missing station fades instead of going black. The star and close buttons and the icon plate in the header look vanilla. A disabled tab ("Sources" with no sources) is readable.

## 0.3.7 (24.11.2026)

* Ядро RYSCore 1.17.3: поля ввода в теме Vanilla Refined рисуются в кегле подписей, а не крупным шрифтом игры; курсор виден на чёрном поле.
* EN: RYSCore 1.17.3: text fields in the Vanilla Refined theme use the size of the labels instead of the game's large font; the caret shows on the black field.

## 0.3.6 (24.11.2026)

* Страницы справки умеют целиться в предмет с данными: `{"id": ..., "components": {...}}`. Так у каждого контроллера Modular Machinery своя справка, а не одна на все машины сразу.
* EN: Help pages can target an item with data components (`{"id": ..., "components": {...}}`), so each Modular Machinery controller gets its own help page.

## 0.3.5 (24.11.2026)

* Иконка мода (витраж «Роза») в списке модов игры; файл иконки для страницы CurseForge лежит в `docs/icon-400.png`.
* EN: Mod icon (stained-glass "Rose") shown in the in-game mod list; a 400x400 icon for the CurseForge page is in `docs/icon-400.png`.

## 0.3.4 (23.11.2026)

* Ядро RYSCore 1.17.2: цифры клавиш у секторов колеса плашками, вкладки колец «Моё | Оператор» больше не наезжают на цифру «1».
* EN: RYSCore 1.17.2: wheel sector keys drawn as key caps, ring tabs no longer overlap the "1".

## 0.3.3 (23.11.2026): английский интерфейс к публикации

* Ядро RYSCore 1.17.1 (подписи клавиш и кнопок мыши по языку игры).
* Логи, сообщения об ошибках и файл отчёта о зависании (`logs/rysindex-freeze-*.txt`) по-английски.
* Убраны 16 неиспользуемых ключей языка.
* EN: RYSCore 1.17.1. Logs, exceptions and the freeze report file are in English. 16 unused lang keys removed.

## 0.3.2 (19.11.2026): перенос в стол кузнеца, горшки группами

* Кнопка «+» у рецептов стола кузнеца теперь раскладывает шаблон, основу и добавку по слотам открытого стола кузнеца. Раньше она была серой с подсказкой «Этот рецепт здесь не применить», даже когда всё нужное лежало в инвентаре. Shift раскладывает сразу на несколько крафтов.
* Ботанические горшки в списке свёрнуты в группы по уровню и типу: обычные, элитные, ультра и мега, у каждого уровня отдельно простые, с воронкой и вощёные. Вместо сотен горшков всех цветов и материалов в списке двенадцать плиток, клик разворачивает группу.

## 0.3.1 (19.11.2026): выдача предметов не роняет их на землю, линза в мире включена, имя мода в подсказке одно

* В режиме выдачи клик по предмету в списке снова кладёт его в курсор. Раньше через раз предмет падал на землю: если ответ сервера приходил раньше, чем отпускалась кнопка мыши, окно сундука или инвентаря принимало отпускание за клик мимо окна и выбрасывало предмет. Так же падал весь стак, когда кликали по списку тем же предметом, чтобы добавить ещё.
* Если выдача включена, но сейчас недоступна (выживание без прав оператора или RYSIndex не стоит на сервере), первый клик по списку показывает подсказку, почему предмет не выдаётся. Дальше клик, как и раньше, открывает рецепты.
* Линза по Alt в мире снова включена по умолчанию, и у тех, кому её выключило обновление 0.2.16, тоже. Если Alt в мире нужен другому моду (например, Create), клавишу линзы можно сменить в окне клавиш, а саму линзу в мире выключить в настройках RYSIndex.
* В подсказке предмета имя мода больше не выводится дважды. Подпись мода пишет и Jade, и RYSIndex, и иногда, в зависимости от запуска игры, обе строки оставались. Теперь подпись проверяется по готовой подсказке: строка с именем мода всегда одна, а текст, где мод упоминается в описании, не трогается.

## 0.3.0 (19.11.2026): мод называется RYSIndex

* RYScope теперь называется RYSIndex: новое имя в списке модов, в настройках и в управлении. Новый jar `rysindex-neoforge-1.21.1-0.3.0.jar` ставится вместо старого `ryscope-…`: старый нужно убрать, иначе в игре будут два просмотрщика сразу.
* Ничего настраивать заново не нужно: при первом запуске закладки, доска целей, настройки, рецепты по умолчанию и станции переезжают из `config/ryscope` в `config/rysindex`, назначенные клавиши переносятся сами. Старая папка остаётся нетронутой.
* На сервере стадии, выданные командой, переезжают вместе с миром; печи и шаблоны обработки AE2 с замещением, сделанные раньше, продолжают работать. Команда теперь `/rysindex stage …`.
* Для авторов сборок: папки ресурсов теперь `rysindex_layouts`, `rysindex_groups`, `rysindex_help`, `rysindex_stages`, `rysindex_recipe_defaults`.


## 0.2.17 (19.11.2026): окно рецептов не прыгает

* Полоса категорий слева в окне предмета теперь видна всегда, даже если категория одна: тогда в ней один выбранный значок. Раньше при одной категории полоса пропадала, и при переходе между вкладками «Рецепты» и «Использования» окно и всё содержимое сдвигались.
* Ширина окна считается сразу по всем вкладкам предмета: переход на «Справку» или «Использования» больше не меняет ширину окна.

## 0.2.16 (19.11.2026): быстрее вход и меньше нагрузки

* Линза по Alt в мире теперь выключена по умолчанию: Alt в мире нужен Create и другим модам. Включить можно в настройках RYScope: «Линза в мире». В окнах линза работает как раньше.
* Вход на сервер быстрее: сервер готовит источники добычи заранее в фоне, а не в момент входа, и не шлёт их заново, если у игрока они уже есть.
* Фоновая загрузка рецептов модов больше не отключается сама после одного случайного сбоя: только после двух подряд. Если она уже отключилась, при обновлении она включается снова.
* Окна над терминалом AE2 на большой сети меньше нагружают игру.
* Подсказки для поиска с `$` готовятся позже и медленнее, чтобы не мешать первым секундам в мире; цели на доске пересчитываются, только когда что-то изменилось в инвентаре, сундуках рядом или сети.

## 0.2.15 (19.11.2026): где искать руду

* У руды в «Источниках», если она встречается не во всех биомах, строка «Биомы: …» и ссылка «На карте»: карта RYSMap открывается с подсвеченными биомами, где эта руда есть.

## 0.2.14 (19.11.2026): шкала энергии машин в своей рамке

* Шкала энергии машин сборки (Квантовый сборщик, Орбитальная кузня и другие мультиблоки Modular Machinery Reborn) больше не торчит из рамки рецепта вниз: рамка рецепта растягивается под неё.

## 0.2.13 (19.11.2026): распаковка пакетов в конце

* Категории PackagedAuto (содержимое и распаковка пакетов, упаковка) и его аддонов стоят в конце списка категорий, рядом со сведениями, а первыми идут настоящие машины. Так во вкладках «Рецепты» и «Использования» и в превью линзы.
* Список таких служебных категорий можно поменять в `config/ryscope/config.json` (`serviceCategories`: мод или мод:категория).

## 0.2.12 (18.11.2026): рецепты JEI родного размера

* Рецепты модов (JEI) в окне снова своего обычного размера, предметы в них 16, как в 0.2.8.
* Увеличенные рецепты остались настройкой «Крупные рецепты JEI» (по умолчанию выключена).
* Широкие рецепты, которые не влезают в окно, по-прежнему уменьшаются и вписываются целиком.

## 0.2.11 (18.11.2026): по перепроверке

* Рецепт JEI чуть шире карточки больше не ужимается вдвое: он остаётся своего размера, а окно рецептов немного расширяется.
* Очень широкий рецепт JEI вписывается в окно целиком и не заходит под кнопку «+» и строку наличия.
* Клик, колесо и перетаскивание в рецепте JEI срабатывают там, где нажали, даже если рядом открыта линза или подсказка закладки (кнопки калькуляторов Mekanism, прокрутка списков).
* Рецепты JEI не мылятся при масштабе интерфейса 125 % и 150 %.
* Если чужой рецепт не может посчитать наличие или перенос, через пару секунд строка пишет «Наличие неизвестно», а «+» гаснет, вместо устаревших значений.
