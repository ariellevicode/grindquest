package app.grindquest.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.unit.dp
import app.grindquest.core.Food
import app.grindquest.core.FoodFinder
import app.grindquest.core.FoodTable
import app.grindquest.core.Helping
import app.grindquest.core.Http
import app.grindquest.core.Look
import app.grindquest.core.Macros
import app.grindquest.core.Portion
import app.grindquest.core.Slot
import java.nio.file.Files
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Logs food by pressing what is on the screen, in every look on every device. The foods are samples. */
class FoodScreenTest : ScreenTest(LocalTime.of(13, 0)) {
    private val food get() = quest.today().food
    private val lunch get() = food.today.slot(Slot.Lunch).eaten.map { it.what }

    private val list = """{"result":{"records":[
        {"Code":1,"smlmitzrach":71010000,"shmmitzrach":"אורז לבן מבושל","english_name":"Rice, white, cooked","food_energy":130,"protein":2.7,"carbohydrates":28.2,"total_fat":0.3},
        {"Code":2,"smlmitzrach":58162110,"shmmitzrach":"פלפל ממולא באורז","english_name":"Pepper stuffed with rice","food_energy":112.5,"protein":5,"carbohydrates":12,"total_fat":5}]}}"""
    private val weights = """{"result":{"records":[{"mmitzrach":"1","mida":"200","mishkal":"160"}]}}"""
    private var product = Http.Answer(404, """{"status":0}""")

    init {
        finder = FoodFinder(Files.createTempDirectory("foods").toFile()) { url ->
            when (url) { FoodTable.FOODS -> Http.Answer(200, list); FoodTable.WEIGHTS -> Http.Answer(200, weights); else -> product }
        }
    }

    @Test fun `trail on a phone`() = phone(Look.Trail)
    @Test fun `scoreboard on a phone`() = phone(Look.Scoreboard)
    @Test fun `day line on a phone`() = phone(Look.DayLine)
    @Test fun `trail on a PC`() = pc(Look.Trail)
    @Test fun `scoreboard on a PC`() = pc(Look.Scoreboard)
    @Test fun `day line on a PC`() = pc(Look.DayLine)
    @Test fun `trail on a watch`() = watch(Look.Trail)
    @Test fun `scoreboard on a watch`() = watch(Look.Scoreboard)
    @Test fun `day line on a watch`() = watch(Look.DayLine)

    private fun phone(look: Look) {
        quest.setLook(look)
        scan = { page = FoodPage.of(page).copy(kind = FoodPage.Kind.Code, about = "7290000000008").toString() }
        show(Tab.Food, 360.dp * 0.9f, 800.dp * 0.9f) { state, actions -> PhoneApp(state, actions, {}) }
        search()
        // Its barcode is in no database, so the label is typed in, once.
        press("Scan")
        wait { says("From the label") }
        type("Name", "Sample cheese")
        listOf("Energy" to "100", "Protein" to "11", "Carbs" to "2", "Fat" to "5").forEach { (line, number) -> type(line, number) }
        press("Save it")
        tapAndType("Amount", "250") // Takes the place of what was there.
        press("Add")
        press("Done")
        assertEquals("250 g", lunch.last().amount)
        assertEquals(250, lunch.last().kcal)
        assertEquals("Sample cheese", assertNotNull(quest.food("7290000000008")).name)
        rest()
        // Next time the same barcode is known right away.
        press(hasContentDescription("Add to dinner"))
        press("Scan")
        wait { says("Goes to") }
        assertTrue(says("Sample cheese"))
    }

    private fun pc(look: Look) {
        quest.setLook(look)
        show(Tab.Food, 1000.dp, 556.dp) { state, actions -> PcApp(state, actions) {} }
        search()
        press("New food")
        type("Name", "Soup from the pot")
        press("One portion")
        type("Energy", "210")
        press("Save it")
        press("Add")
        press("Done")
        assertEquals("1 portion", lunch.last().amount)
        rest()
    }

    /** Rice from the list, a cup and a half of it. */
    private fun search() {
        press(hasContentDescription("Add to lunch"))
        type("Search, or type a barcode", "rice")
        wait { says("Rice, white, cooked") }
        press("Rice, white, cooked")
        press(hasContentDescription("More"))
        press("Add")
        assertEquals("1.5 cups, 240 g", lunch.single().amount)
        assertEquals(312, food.today.kcal)
        type("Search, or type a barcode", "")
    }

    /** The two foods as a meal, eaten again, put right, and yesterday filled in. */
    private fun rest() {
        press(hasContentDescription("Add to lunch"))
        press("Save this as a meal")
        type("Name of the meal", "My usual")
        press("Done")
        assertEquals("My usual", food.meals.single().name)
        assertEquals(2, food.meals.single().items.size)
        press("Done")
        press(hasContentDescription("Add to snacks"))
        pressBeside("My usual", "Add")
        press("Done")
        assertEquals(4, food.today.eaten.size)

        press("Rice, white, cooked")
        press(hasContentDescription("Less"))
        press("Dinner")
        press("Save")
        assertEquals("1 cup, 160 g", food.today.slot(Slot.Dinner).eaten.single().what.amount)
        press("Rice, white, cooked")
        press("Remove")
        assertEquals(3, food.today.eaten.size)

        press(hasContentDescription("The day before"))
        assertTrue(says("Yesterday"))
        press(hasContentDescription("Add to breakfast"))
        pressBeside("My usual", "Add")
        press("Done")
        assertEquals(2, food.days[5].slot(Slot.Breakfast).eaten.size)
        press(hasContentDescription("The day after"))
        assertTrue(says("Today"))
    }

    private fun watch(look: Look) {
        val rice = Food("r", "Rice", Macros(130.0, 2.7, 28.2, 0.3), portions = listOf(Portion("cup", 160.0)))
        quest.setLook(look)
        quest.saveMeal("My usual", listOf(rice.helping(), Helping(Food("c", "Chicken", Macros(165.0, 31.0, 0.0, 3.6)), 200.0)))
        show(Tab.Food, 260.dp, 260.dp) { state, actions -> WatchApp(state.today, actions, 2) }
        press("My usual")
        assertEquals(538, food.today.kcal)
        // The two foods are now there to pick by themselves.
        press("200 g, 330 kcal")
        assertEquals(868, food.today.kcal)
        press("Take back")
        assertEquals(538, food.today.kcal)
        // A meal goes back as it came.
        press("Take back")
        assertTrue(food.today.empty)
    }

    /** The list and the barcodes come from other threads. */
    private fun wait(until: () -> Boolean) {
        repeat(100) { settle(); if (until()) return; Thread.sleep(20) }
        error("It never came")
    }
}
