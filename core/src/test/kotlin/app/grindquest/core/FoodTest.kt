package app.grindquest.core

import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Made-up foods and made-up days. */
class FoodTest {
    private val day = LocalDate.of(2026, 12, 24)
    private var clock = at(13, 5)
    private fun at(h: Int, m: Int, d: LocalDate = day) =
        LocalDateTime.of(d.year, d.month, d.dayOfMonth, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun quest(device: String = "phone", journal: Journal = MemoryJournal()) = Quest(journal, device, { clock }, { ZoneOffset.UTC })
    private fun Quest.food() = today().food
    private val rice = Food("r", "Rice, cooked", Macros(130.0, 2.7, 28.0, 0.3), portions = listOf(Portion("cup", 160.0)))
    private val chicken = Food("c", "Chicken breast", Macros(165.0, 31.0, 0.0, 3.6))
    private val bread = Food("b", "Bread", Macros(250.0, 9.0, 47.0, 3.0), portions = listOf(Portion("slice", 30.0)))

    // A day

    @Test fun `numbers that were put right are used from then on`() {
        val q = quest()
        val food = q.saveFood(Food("", "Oat bar", Macros(400.0, 8.0, 60.0, 14.0)))
        q.eat(Helping(food, 50.0))
        q.saveFood(food.copy(per100 = Macros(440.0, 10.0, 60.0, 16.0)))
        q.eat(q.today().food.recent.single().what)
        assertEquals(listOf(200, 220), q.today().food.today.eaten.map { it.what.kcal })
    }

    @Test fun `a new install has an empty day and goals anyone could start from`() {
        val today = quest().food().today
        assertTrue(today.empty)
        assertEquals("2,000 left", today.note)
        assertEquals("100 g to go", today.protein.note)
        assertEquals("Nothing yet", today.slot(Slot.Lunch).names)
    }

    @Test fun `logging adds up by the gram`() {
        val q = quest()
        q.eat(Helping(chicken, 180.0))
        q.eat(rice.helping())
        val today = q.food().today
        assertEquals(505, today.kcal) // 297 + 208
        assertEquals("60 of 100 g", today.protein.text)
        assertEquals("205 g left", today.carbs.note)
        assertEquals("1,495 left", today.note)
        val lunch = today.slot(Slot.Lunch)
        assertEquals("Chicken breast, Rice, cooked", lunch.names)
        assertEquals(listOf("180 g", "1 cup, 160 g"), lunch.eaten.map { it.what.amount })
    }

    @Test fun `past the goal the bar stays full and the number keeps counting`() {
        val q = quest()
        q.setGoals(Goals(kcal = 1500, protein = 50, fat = 20))
        q.eat(Helping(chicken, 1000.0))
        val today = q.food().today
        assertEquals("150 over", today.note)
        assertEquals(1f, today.fraction)
        assertEquals("goal reached", today.protein.note)
        assertEquals("16 g over", today.fat.note)
    }

    @Test fun `amounts read the way people say them`() {
        assertEquals("2 slices, 60 g", bread.helping().counted(2.0).amount)
        assertEquals("0.5 slice, 15 g", bread.helping().counted(0.5).amount)
        assertEquals("150 g", Helping(chicken, 150.0).amount)
        assertEquals("250 ml", Helping(chicken.copy(liquid = true), 250.0).amount)
        assertEquals("1.5 portions", Food.whole("", "Lunch out", Macros(700.0)).helping().counted(1.5).amount)
        assertEquals("3 small bunches", "3 " + Text.many("small bunch", 3.0))
        assertEquals("pieces, large", Text.many("piece, large", 2.0))
        assertEquals("leaves", Text.many("leaf", 2.0))
        assertEquals("candies", Text.many("candy", 2.0))
    }

    @Test fun `what is logged goes to the meal of that hour`() {
        val hours = mapOf(7 to Slot.Breakfast, 11 to Slot.Breakfast, 13 to Slot.Lunch, 16 to Slot.Snack, 20 to Slot.Dinner, 23 to Slot.Snack, 2 to Slot.Snack)
        for ((hour, slot) in hours) assertEquals(slot, Slot.at(hour * 60), "at $hour")
        val q = quest()
        q.eat(bread.helping(), Slot.Breakfast)
        assertEquals(1, q.food().today.slot(Slot.Breakfast).eaten.size)
    }

    @Test fun `something eaten can be changed, moved and taken out`() {
        val q = quest()
        q.eat(bread.helping())
        val eaten = q.food().today.eaten.single()
        q.changeEaten(eaten.id, eaten.what.counted(3.0), Slot.Snack)
        val changed = q.food().today.slot(Slot.Snack).eaten.single()
        assertEquals("3 slices, 90 g", changed.what.amount)
        assertEquals(eaten.minute, changed.minute)
        q.changeEaten(changed.id, changed.what.counted(0.0), Slot.Snack)
        assertTrue(q.food().today.empty)
    }

    @Test fun `yesterday can still be filled in`() {
        val q = quest()
        q.eat(bread.helping(), Slot.Dinner, day.minusDays(1))
        val food = q.food()
        assertTrue(food.today.empty)
        assertEquals("Yesterday", food.days[5].label)
        assertEquals("Tue 22 Dec", food.days[4].label)
        assertEquals("19:30", Text.clock(food.day(day.minusDays(1)).slot(Slot.Dinner).eaten.single().minute))
        assertTrue(food.undo.isEmpty()) // Nothing from today to take back.
    }

    @Test fun `the latest can be taken back for a while`() {
        val q = quest()
        q.eat(bread.helping())
        clock = at(13, 20)
        q.eat(rice.helping())
        assertEquals("Rice, cooked", q.food().undo.single().what.food.name)
        q.undoEaten()
        // Everything that came with one tap goes with one tap, and what was there before stays.
        q.eat(listOf(rice.helping(), bread.helping()))
        assertEquals(2, q.food().undo.size)
        q.undoEaten()
        assertEquals("Bread", q.food().today.eaten.single().what.food.name.take(5))
        clock = at(14, 0)
        assertTrue(q.food().undo.isEmpty())
    }

    @Test fun `the day line gets one stop for each meal`() {
        val q = quest()
        clock = at(8, 0); q.eat(bread.helping())
        clock = at(13, 0); q.eat(Helping(chicken, 100.0)); q.eat(rice.helping())
        clock = at(14, 0)
        val stops = q.today().past.filter { it.kind == EventKind.Food }
        assertEquals(listOf("Breakfast, 75 kcal", "Lunch, 373 kcal"), stops.map { it.title })
        assertEquals("Chicken breast, Rice, cooked", stops[1].note)
        assertEquals("13:00", stops[1].time)
    }

    @Test fun `food counts by protein, and only for someone who logs food`() {
        val q = quest()
        q.setGoals(Goals(waterMl = 2000, protein = 100))
        q.removeSupplement("creatine")
        q.drink(1000)
        assertEquals(50, q.today().percent)
        q.eat(Helping(chicken, 100.0)) // 31 g
        assertEquals(40, q.today().percent)
        q.eat(Helping(bread, 1000.0)) // Now more than enough, and it stays at the goal.
        assertEquals(75, q.today().percent)
        // The next morning it still counts, a week later it no longer does.
        clock = at(9, 0, day.plusDays(1)); q.drink(2000)
        assertEquals(50, q.today().percent)
        clock = at(9, 0, day.plusDays(8)); q.drink(2000)
        assertEquals(100, q.today().percent)
    }

    // Saved foods and meals

    @Test fun `a label is typed once and found by its barcode ever after, on every device`() {
        val phone = quest(); val watch = quest("watch")
        phone.saveFood(Food("", " Oat   bar ", Macros(400.0, 10.0, 60.0, 12.0), barcode = "5901234123457"))
        watch.receive(phone.recent(1))
        val found = assertNotNull(watch.food("5901234123457"))
        assertEquals("Oat bar", found.name)
        // The same barcode typed on two devices is still one food.
        watch.saveFood(found.copy(name = "Oat bar, honey"))
        clock += 1000
        phone.receive(watch.recent(1))
        assertEquals(listOf("Oat bar, honey"), phone.food().saved.map { it.name })
    }

    @Test fun `changing a saved food leaves what was eaten alone`() {
        val q = quest()
        val bar = q.saveFood(Food("", "Oat bar", Macros(400.0, 10.0, 60.0, 12.0)))
        q.eat(Helping(bar, 100.0))
        q.saveFood(bar.copy(per100 = Macros(200.0)))
        assertEquals(400, q.food().today.kcal)
        q.removeFood(bar.id)
        assertEquals(0, q.food().saved.size)
        assertEquals("Oat bar", q.food().today.eaten.single().what.food.name)
    }

    @Test fun `a saved meal is one tap, and reaches the watch however old it is`() {
        val phone = quest(); val watch = quest("watch")
        phone.saveMeal("Chicken and rice", listOf(Helping(chicken, 180.0), rice.helping()))
        clock = at(13, 0, day.plusDays(200))
        watch.receive(phone.recent(3))
        val meal = watch.food().meals.single()
        assertEquals("2 foods, 505 kcal", meal.note)
        watch.eat(meal.items)
        phone.receive(watch.recent(3))
        assertEquals(505, phone.food().today.kcal)
        assertEquals(2, phone.food().today.slot(Slot.Lunch).eaten.size)
        phone.saveMeal("Chicken rice bowl", meal.items.dropLast(1), meal.id)
        assertEquals("1 food, 297 kcal", phone.food().meals.single().note)
        phone.removeMeal(meal.id)
        assertEquals(0, phone.food().meals.size)
    }

    @Test fun `what is eaten often comes first at its own time of day`() {
        val q = quest()
        clock = at(8, 0); q.eat(bread.helping())
        clock = at(13, 0); q.eat(rice.helping()); q.eat(rice.helping().counted(2.0))
        val food = q.food()
        assertEquals(listOf("Rice, cooked", "Bread"), food.recent.map { it.what.food.name })
        assertEquals("2 cups, 320 g", food.recent.first().what.amount) // Once, with the last amount.
        assertEquals("Bread", food.recent(Slot.Breakfast).first().what.food.name)
    }

    @Test fun `data from before the food log still opens`() {
        val file = File.createTempFile("journal", ".jsonl").apply { deleteOnExit() }
        file.writeText(
            """
            {"key":"set/goals","at":1,"by":"phone","body":{"waterMl":3000,"glassMl":300,"steps":9000,"sleepMin":450,"wakeMin":400,"bedMin":1380,"workouts":4}}
            {"key":"drink/a","at":2,"by":"phone","body":{"day":"2026-12-24","ml":300,"time":${at(9, 0)}}}
            """.trimIndent() + "\n",
        )
        val q = quest(journal = FileJournal(file))
        assertEquals(3000, q.goals.waterMl)
        assertEquals(2000, q.goals.kcal)
        assertEquals(5, q.today().percent) // 300 of 3000 ml, no creatine, and no food in it.
        q.eat(bread.helping())
        assertEquals(75, quest(journal = FileJournal(file)).food().today.kcal)
    }

    @Test fun `an older version keeps food records it doesn't understand`() {
        val q = quest()
        q.receive(listOf(Record("eaten/x", 5, "watch", GrindJson.parseToJsonElement("""{"day":"2026-12-24","slot":"Elevenses"}"""))))
        assertTrue(q.food().today.empty)
        assertTrue(q.recent(1000000).any { it.key == "eaten/x" } || q.recent(30000).any { it.key == "eaten/x" })
    }

    // The ministry's list. The rows are invented, in the shape of the real answer.

    private val foods = """{"help":"x","success":true,"result":{"records":[
        {"Code":1,"smlmitzrach":71010000,"shmmitzrach":"אורז לבן מבושל ","english_name":"Rice, white, cooked, NS as to fat added in cooking","food_energy":130,"protein":2.7,"carbohydrates":28.2,"total_fat":0.3},
        {"Code":"2","smlmitzrach":11111000,"shmmitzrach":"חלב 3% שומן","english_name":"Milk, 3% fat","food_energy":59,"protein":3.3,"carbohydrates":4.7,"total_fat":3},
        {"Code":3,"smlmitzrach":58162110,"shmmitzrach":"פלפל ממולא באורז","english_name":"Pepper stuffed with rice","food_energy":112.5,"protein":null,"carbohydrates":12,"total_fat":5},
        {"Code":4,"smlmitzrach":90000012,"shmmitzrach":"FFQ-אורז","english_name":"FFQ-rice","food_energy":100,"protein":1,"carbohydrates":1,"total_fat":1},
        {"Code":5,"smlmitzrach":75000000,"shmmitzrach":"אורז בר","english_name":null,"food_energy":null,"protein":1,"carbohydrates":1,"total_fat":1}
        ],"total":5}}"""
    private val weights = """{"success":true,"result":{"records":[
        {"mmitzrach":"1","mida":"300","mishkal":"12"},{"mmitzrach":"1","mida":"200","mishkal":"160"},{"mmitzrach":"1","mida":"700","mishkal":"1"},
        {"mmitzrach":"2","mida":"200","mishkal":"240"},{"mmitzrach":"2","mida":"200","mishkal":"0"},{"mmitzrach":"3","mida":"100","mishkal":"210"}]}}"""

    @Test fun `the list is read, saved and read back`() {
        val table = FoodTable.read(FoodTable.parse(foods, weights).save())
        assertEquals(3, table.size)
        val rice = table.search("rice").first()
        assertEquals("Rice, white, cooked", rice.name)
        assertEquals(listOf(Portion("cup", 160.0), Portion("tablespoon", 12.0)), rice.portions)
        assertEquals("1 cup, 160 g", rice.helping().amount)
        assertEquals(208, rice.helping().kcal)
    }

    @Test fun `it is searched in Hebrew and in English`() {
        val table = FoodTable.parse(foods, weights)
        assertEquals(listOf("אורז לבן מבושל"), table.search("אורז").map { it.name }) // "באורז" doesn't start with it.
        assertEquals(listOf("Rice, white, cooked", "Pepper stuffed with rice"), table.search("RICE").map { it.name })
        assertEquals("Milk, 3% fat", table.search("milk 3%").single().name)
        assertEquals("חלב 3% שומן", table.search("חלב 3").single().name)
        assertEquals("Pepper stuffed with rice", table.search("ric pep").single().name)
        assertEquals(emptyList(), table.search("  "))
        assertEquals(emptyList(), table.search("ice"))
    }

    @Test fun `the list is downloaded once and then works without a connection`() {
        val folder = Files.createTempDirectory("foods").toFile()
        val asked = ArrayList<String>()
        var online = false
        fun finder() = FoodFinder(folder) { url ->
            asked += url
            if (!online) error("no connection")
            Http.Answer(200, if (url == FoodTable.FOODS) foods else weights)
        }
        fun FoodFinder.wait(): FoodFinder.Status {
            prepare()
            repeat(200) { if (status.value != FoodFinder.Status.Loading) return status.value; Thread.sleep(10) }
            return status.value
        }
        val first = finder()
        assertEquals(FoodFinder.Status.Failed, first.wait())
        assertEquals(listOf(bread, chicken), first.search("bre", listOf(chicken, bread))) // Own foods never need it.
        online = true
        assertEquals(FoodFinder.Status.Ready, first.wait())
        assertEquals(3, first.size)
        online = false
        val later = finder()
        val before = asked.size
        assertEquals(FoodFinder.Status.Ready, later.wait())
        assertEquals("Rice, white, cooked", later.search("rice", emptyList()).first().name)
        assertEquals(before, asked.size)
        assertTrue(asked.none { "rice" in it || "bre" in it }) // What someone looks for stays here.
    }

    @Test fun `a search over the whole list is instant`() {
        val rows = List(4600) { FoodTable.Row("$it", "מאכל מספר $it עם אורז", "Dish number $it, with rice, cooked in oil", Macros(100.0), emptyList()) }
        val table = FoodTable(rows)
        repeat(50) { table.search("rice cooked") }
        val start = System.nanoTime()
        repeat(20) { table.search("rice cooked") }
        val each = (System.nanoTime() - start) / 20e6
        assertTrue(each < 40, "took $each ms")
    }

    // Barcodes

    @Test fun `a barcode is only taken when its check digit fits`() {
        assertEquals("5901234123457", Barcode.clean("590 1234 12345 7"))
        assertEquals("0036000291452", Barcode.clean("036000291452")) // The American form gets its zero.
        assertEquals("96385074", Barcode.clean("96385074"))
        assertNull(Barcode.clean("5901234123458"))
        assertNull(Barcode.clean("milk"))
        assertNull(Barcode.clean(""))
        assertTrue(Barcode.looksLike("5901234123458"))
        assertFalse(Barcode.looksLike("milk 3%"))
        assertTrue(Barcode.ofShop("2012345678900"))
    }

    private fun product(body: String) = FoodFinder.product("5901234123457", """{"code":"5901234123457","status":1,"product":$body}""")

    @Test fun `a product with all its numbers is ready to log`() {
        val found = assertIs<Lookup.Found>(product("""{"product_name":"","product_name_he":"חטיף","brands":"Some brand, Other","quantity":"80 g","serving_quantity":"25",
            "nutriments":{"energy-kcal_100g":535,"proteins_100g":17,"carbohydrates_100g":"49","fat_100g":30}}""")).food
        assertEquals("חטיף", found.name)
        assertEquals("Some brand", found.brand)
        assertEquals(listOf(Portion("serving", 25.0), Portion("pack", 80.0)), found.portions)
        assertEquals("535 kcal in 100 g", found.note)
        assertEquals("Open Food Facts", found.credit)
    }

    @Test fun `energy that is only in kilojoules is converted`() {
        val found = assertIs<Lookup.Found>(product("""{"product_name":"Drink","quantity":"1.5 L","nutriments":{"energy_100g":180,"proteins_100g":0,"carbohydrates_100g":10.6,"fat_100g":0}}""")).food
        assertEquals(43, found.per100.kcal.toInt())
        assertTrue(found.liquid)
        assertEquals("1 pack, 1500 ml", found.helping().amount)
    }

    @Test fun `a product without its numbers asks for the label and keeps what is known`() {
        val partly = assertIs<Lookup.Partly>(product("""{"product_name":"Crackers","nutriments":{"energy-kcal_100g":430}}""")).food
        assertEquals("Crackers", partly.name)
        assertEquals(430.0, partly.per100.kcal)
        assertIs<Lookup.Unknown>(product("{}"))
    }

    @Test fun `no connection, no such product and a busy server are told apart`() {
        val folder = Files.createTempDirectory("foods").toFile()
        fun ask(barcode: String = "5901234123457", http: Http) = FoodFinder(folder, http).product(barcode)
        assertEquals(Lookup.Offline, ask { error("no connection") })
        assertEquals(Lookup.Offline, ask { Http.Answer(429, "slow down") })
        assertEquals(Lookup.Unknown, ask { Http.Answer(404, "") })
        assertEquals(Lookup.Unknown, ask { Http.Answer(200, """{"status":0}""") })
        assertEquals(Lookup.Unknown, ask("2012345678900") { error("a shop's own code is never looked up") })
        var asked = ""
        ask { asked = it; Http.Answer(404, "") }
        assertTrue(asked.startsWith("https://world.openfoodfacts.org/api/v2/product/5901234123457.json?fields="))
    }

    @Test fun `pack sizes`() {
        assertEquals(80.0 to false, FoodFinder.size("80 g"))
        assertEquals(1500.0 to true, FoodFinder.size("1.5 L"))
        assertEquals(250.0 to true, FoodFinder.size("250 מ\"ל"))
        assertEquals(500.0 to false, FoodFinder.size("500 גרם"))
        assertEquals(330.0 to true, FoodFinder.size("6 x 330ml"))
        assertNull(FoodFinder.size("large"))
    }

    @Test fun `a label that can't be right is noticed`() {
        assertFalse(rice.doubtful)
        assertFalse(chicken.doubtful)
        assertTrue(Food("x", "x", Macros(50.0, 10.0, 60.0, 12.0)).doubtful)
        assertTrue(Food("x", "x", Macros(2200.0, 10.0, 60.0, 12.0)).doubtful) // Kilojoules typed as kcal.
    }
}
