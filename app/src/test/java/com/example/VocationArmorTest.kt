package com.example

import com.example.game.engine.GameEngine
import com.example.game.model.ItemCatalog
import com.example.game.model.ItemCategory
import com.example.game.model.RecipeCatalog
import com.example.game.model.SkillProgress
import com.example.game.model.SkillType
import com.example.game.model.Vocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mages and Paladins get armor lines that use their own main skill instead of Shielding. */
class VocationArmorTest {

    private val slots = listOf(ItemCategory.ARMOR, ItemCategory.HELMET, ItemCategory.LEGS, ItemCategory.BOOTS)
    private val bands = listOf(8, 20, 28, 36, 45, 60)
    private val crafted = RecipeCatalog.forgingRecipes.map { it.outputItemId }.toSet()

    @Test
    fun mageAndPaladinHaveAFullSetAtEveryTier() {
        for ((voc, skill) in listOf(Vocation.MAGE to SkillType.MAGIC, Vocation.PALADIN to SkillType.DISTANCE)) {
            for (cat in slots) for (lvl in bands) {
                val piece = ItemCatalog.all.values.singleOrNull { it.category == cat && it.requiredLevel == lvl && it.preferredVocation == voc }
                    ?: error("$voc has no $cat at Lv $lvl")
                assertEquals(skill, piece.requiredSkill?.first)
                assertTrue("${piece.id} must be craftable", piece.id in crafted)
                // Lighter than plate of the same level, but with a vocation bonus
                val plate = ItemCatalog.all.values.first { it.category == cat && it.requiredLevel == lvl && it.requiredSkill?.first == SkillType.SHIELDING }
                assertTrue("${piece.id} should be lighter armor than ${plate.id}", piece.armor < plate.armor)
                if (voc == Vocation.MAGE) assertTrue(piece.bonusMaxMp > 0) else assertTrue(piece.bonusMaxHp > 0)
            }
        }
    }

    @Test
    fun aMageCanWearRobesWithoutShieldingAndGainsMana() {
        val base = GameEngine.createNewWorld("Robed")
        val mage = base.copy(vocation = Vocation.MAGE, level = 60, skills = base.skills.copy(magic = SkillProgress(55, 0.0), shielding = SkillProgress(15, 0.0)))
        val robe = ItemCatalog.get("sovereign_robe")
        assertTrue(mage.meetsEquipRequirements(robe))
        assertFalse(mage.meetsEquipRequirements(ItemCatalog.get("emberforged_warplate")))
        val dressed = mage.copy(equipment = mage.equipment.copy(armorId = "sovereign_robe", helmetId = "sovereign_hood"))
        assertEquals(mage.maxMp + 300, dressed.effectiveMaxMp())
    }
}
