package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.BasicFood
import io.github.leand12.grocy.catalog.Profiles
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Regras que a base de dados garante sozinha: FKs, CHECKs, unicidade e exclusão. */
class SchemaTest {
    private val db = TestDatabase.fresh().apply { seedCatalog() }

    @Test
    fun `as chaves dos básicos são as do catálogo partilhado`() {
        db.rejects("23514", "UPDATE product SET basic_key = 'outro' WHERE id = '$LEITE'")
        db.transaction(*BasicFood.entries.map { "UPDATE product SET basic_key = '${it.key}' WHERE id = '$LEITE'" }.toTypedArray())
    }

    @Test
    fun `apagar um código regista o apagamento`() {
        db.sql("DELETE FROM product_barcode WHERE id = '$MIMOSA'")
        assertEquals("product_barcode", db.value("SELECT entity FROM sync_tombstone WHERE entity_id = '$MIMOSA'"))
    }

    @Test
    fun `nomes de produto são únicos entre irmãos, sem distinguir maiúsculas`() {
        // Entre os produtos sem pai
        db.rejects("23505", "INSERT INTO product (name, dimension, display_unit_id, profile_key) VALUES ('leite MEIO-gordo', 'volume', $LITRO, 'chilled')")

        // Uma variedade pode ter o nome de um produto simples, ou de uma variedade de outra família
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, profile_key) VALUES ('$BATATA', 'Batata', 'mass', $GRAMA, 'whole')")
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, profile_key) VALUES ('$TUBERCULO', 'Tubérculo', 'mass', $GRAMA, 'whole')")
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, parent_id) VALUES ('$BATATA_ROXA', 'Roxa', 'mass', $GRAMA, '$BATATA')")
        db.sql("INSERT INTO product (name, dimension, display_unit_id, parent_id) VALUES ('Roxa', 'mass', $GRAMA, '$TUBERCULO')")
        db.sql("INSERT INTO product (name, dimension, display_unit_id, profile_key) VALUES ('Roxa', 'mass', $GRAMA, 'whole')")

        // Dentro da mesma família, não
        db.rejects("23505", "INSERT INTO product (name, dimension, display_unit_id, parent_id) VALUES ('ROXA', 'mass', $GRAMA, '$BATATA')")
        // Nem ao sair da família, ou ao mudar de família, para um nome que lá já existe
        db.rejects("23505", "UPDATE product SET parent_id = NULL, profile_key = 'whole' WHERE id = '$BATATA_ROXA'")
        db.rejects("23505", "UPDATE product SET parent_id = '$TUBERCULO' WHERE id = '$BATATA_ROXA'")
        db.sql("UPDATE product SET parent_id = NULL, profile_key = 'whole', name = 'Batata roxa' WHERE id = '$BATATA_ROXA'")
    }

    @Test
    fun `stock mínimo só em quantity e manter sempre em casa só em presence`() {
        db.rejects(
            "23514",
            "INSERT INTO product (name, dimension, stock_mode, min_stock, display_unit_id, profile_key) VALUES ('Sal', 'mass', 'presence', 100, $GRAMA, 'quiet')",
        )
        db.rejects(
            "23514",
            "INSERT INTO product (name, dimension, keep_in_stock, display_unit_id, profile_key) VALUES ('Sal', 'mass', true, $GRAMA, 'quiet')",
        )
    }

    @Test
    fun `o lote respeita o modo do produto`() {
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, storage, qty) VALUES ('$LEITE', 'quantity', 'ambient', 2000)")
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, storage, qty, price) VALUES ('$TOMILHO', 'presence', 'ambient', NULL, 1.99)")

        db.rejects("23514", "INSERT INTO stock_lot (product_id, stock_mode, storage, qty) VALUES ('$LEITE', 'quantity', 'ambient', NULL)")
        db.rejects("23514", "INSERT INTO stock_lot (product_id, stock_mode, storage, qty) VALUES ('$TOMILHO', 'presence', 'ambient', 5)")
        db.rejects("23503", "INSERT INTO stock_lot (product_id, stock_mode, storage, qty) VALUES ('$LEITE', 'presence', 'ambient', NULL)")
        db.rejects("23514", "INSERT INTO stock_lot (product_id, stock_mode, storage, qty, price_per_qty) VALUES ('$LEITE', 'quantity', 'ambient', 1, 1000)")
        db.rejects("23503", "INSERT INTO stock_lot (product_id, stock_mode, storage, qty, barcode_id) VALUES ('$LEITE', 'quantity', 'ambient', 1, '$OVOS_DUZIA')")
    }

    @Test
    fun `mudar o modo do produto propaga-se aos lotes e recusa lotes incompatíveis`() {
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, storage, qty) VALUES ('$LEITE', 'quantity', 'ambient', 2000)")
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, storage, qty) VALUES ('$TOMILHO', 'presence', 'ambient', NULL)")

        db.rejects("23514", "UPDATE product SET stock_mode = 'presence' WHERE id = '$LEITE'")
        db.rejects("23514", "UPDATE product SET stock_mode = 'quantity', keep_in_stock = false WHERE id = '$TOMILHO'")

        db.sql("UPDATE stock_lot SET qty = 0 WHERE product_id = '$TOMILHO'")
        db.sql("UPDATE product SET stock_mode = 'quantity', keep_in_stock = false WHERE id = '$TOMILHO'")
        assertEquals("quantity", db.value("SELECT stock_mode::text FROM stock_lot WHERE product_id = '$TOMILHO'"))
    }

    @Test
    fun `um produto com lotes não pode ser apagado`() {
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, storage, qty) VALUES ('$LEITE', 'quantity', 'ambient', 0)")
        db.rejects("23503", "DELETE FROM product WHERE id = '$LEITE'")
    }

    @Test
    fun `apagar um produto sem lotes apaga em cascata e regista cada apagamento`() {
        db.sql("INSERT INTO shopping_list_item (list_id, product_id, qty) VALUES ('$LISTA_CONTINENTE', '$OVOS', 12)")
        db.sql("DELETE FROM product WHERE id = '$OVOS'")
        assertEquals(
            "product,product_barcode,product_unit,shopping_list_item",
            db.value(
                """
                SELECT string_agg(entity, ',' ORDER BY entity) FROM sync_tombstone
                WHERE version = (SELECT version FROM sync_state)
                """,
            ),
        )
    }

    @Test
    fun `a versão dos tombstones apagados nunca passa a versão atual`() {
        assertEquals(0L, db.long("SELECT purged_version FROM sync_state"))
        db.rejects("23514", "UPDATE sync_state SET purged_version = version + 1")
        db.rejects("23514", "UPDATE sync_state SET purged_version = -1")
        db.sql("UPDATE sync_state SET purged_version = version")
    }

    @Test
    fun `os relógios das listas e dos itens são objetos`() {
        assertEquals("{}", db.value("SELECT field_clock::text FROM shopping_list WHERE id = '$LISTA_CONTINENTE'"))
        db.rejects("23514", "UPDATE shopping_list SET field_clock = '[]' WHERE id = '$LISTA_CONTINENTE'")
        db.rejects("23514", "INSERT INTO shopping_list_item (list_id, free_text, field_clock) VALUES ('$LISTA_CONTINENTE', 'pão', '1')")
    }

    @Test
    fun `itens da lista de compras`() {
        db.sql("INSERT INTO shopping_list_item (list_id, free_text) VALUES ('$LISTA_CONTINENTE', 'pão do dia')")

        // Produto ou texto livre, nunca os dois; texto livre sem quantidade nem código
        db.rejects("23514", "INSERT INTO shopping_list_item (list_id, product_id, free_text) VALUES ('$LISTA_CONTINENTE', '$LEITE', 'x')")
        db.rejects("23514", "INSERT INTO shopping_list_item (list_id, free_text, qty) VALUES ('$LISTA_CONTINENTE', 'x', 1)")
        // Riscado tem sempre carted_at; preço por quantidade exige preço
        db.rejects("23514", "INSERT INTO shopping_list_item (list_id, product_id, in_cart) VALUES ('$LISTA_CONTINENTE', '$OVOS', true)")
        db.rejects("23514", "INSERT INTO shopping_list_item (list_id, product_id, price_per_qty) VALUES ('$LISTA_CONTINENTE', '$OVOS', 12)")
        // O código lido tem de ser do produto do item
        db.rejects(
            "23503",
            "INSERT INTO shopping_list_item (list_id, product_id, barcode_id) VALUES ('$LISTA_CONTINENTE', '$LEITE', '$OVOS_DUZIA')",
        )
    }

    @Test
    fun `só há um item automático por produto, mesmo depois de o mover`() {
        db.sql(
            """
            INSERT INTO shopping_list_item (id, list_id, product_id, qty, source)
            VALUES ('$ITEM_LEITE', '$LISTA_CONTINENTE', '$LEITE', 2000, 'auto')
            """,
        )
        db.rejects("23505", "INSERT INTO shopping_list_item (list_id, product_id, source) VALUES ('$LISTA_LIDL', '$LEITE', 'auto')")

        db.sql("UPDATE shopping_list_item SET list_id = '$LISTA_LIDL' WHERE id = '$ITEM_LEITE'")
        db.rejects("23505", "INSERT INTO shopping_list_item (list_id, product_id, source) VALUES ('$LISTA_CONTINENTE', '$LEITE', 'auto')")
    }

    @Test
    fun `aplicar uma lista marca o item e liberta o item automático`() {
        db.sql(
            """
            INSERT INTO shopping_list_item (id, list_id, product_id, qty, source, in_cart, carted_at)
            VALUES ('$ITEM_LEITE', '$LISTA_CONTINENTE', '$LEITE', 2000, 'auto', true, now())
            """,
        )
        db.transaction(
            "INSERT INTO stock_batch (id) VALUES ('$BATCH')",
            """
            INSERT INTO stock_lot (id, product_id, stock_mode, storage, qty, purchased_on, store_id)
            VALUES ('$LOTE', '$LEITE', 'quantity', 'ambient', 2000, current_date, '$CONTINENTE')
            """,
            "INSERT INTO stock_movement (batch_id, lot_id, kind, qty_before, qty_after) VALUES ('$BATCH', '$LOTE', 'purchase', 0, 2000)",
            "UPDATE shopping_list_item SET applied_batch_id = '$BATCH' WHERE id = '$ITEM_LEITE'",
        )

        db.rejects("23514", "INSERT INTO stock_movement (batch_id, lot_id, kind, qty_before, qty_after) VALUES ('$BATCH', '$LOTE', 'adjust', 5, 5)")
        db.rejects("23514", "UPDATE shopping_list_item SET in_cart = false, carted_at = NULL WHERE id = '$ITEM_LEITE'")
        db.sql("INSERT INTO shopping_list_item (list_id, product_id, source) VALUES ('$LISTA_CONTINENTE', '$LEITE', 'auto')")
    }

    @Test
    fun `apagar um utilizador não deixa órfãos`() {
        val hash = "\$argon2id\$v=19\$m=65536,t=3,p=4\$c2FsdA\$aGFzaA"
        db.sql("INSERT INTO app_user (id, username, display_name) VALUES ('$UTILIZADOR', 'leandro', 'Leandro')")
        db.sql("INSERT INTO user_password VALUES ('$UTILIZADOR', '$hash')")
        db.sql("INSERT INTO auth_token (id, user_id, kind, name, token_hash) VALUES ('$TOKEN', '$UTILIZADOR', 'device', 'Pixel', sha256('segredo'))")
        db.sql("INSERT INTO applied_op VALUES (uuidv7(), '$TOKEN')")
        db.sql("INSERT INTO user_setting VALUES ('$UTILIZADOR', 'tema', '\"escuro\"')")
        db.sql(
            """
            INSERT INTO shopping_list_item (id, list_id, product_id, in_cart, carted_at, carted_by)
            VALUES ('$ITEM_LEITE', '$LISTA_CONTINENTE', '$LEITE', true, now(), '$UTILIZADOR')
            """,
        )

        db.rejects("23514", "INSERT INTO auth_token (user_id, kind, name, token_hash) VALUES ('$UTILIZADOR', 'web', 'Firefox', sha256('outro'))")
        db.rejects("23514", "INSERT INTO app_user (username, display_name) VALUES ('Leandro', 'x')")

        db.sql("DELETE FROM app_user WHERE id = '$UTILIZADOR'")
        for (table in listOf("auth_token", "user_password", "applied_op", "user_setting")) {
            assertEquals(0L, db.long("SELECT count(*) FROM $table"), table)
        }
        assertNull(db.value("SELECT carted_by FROM shopping_list_item WHERE id = '$ITEM_LEITE'"))
    }

    @Test
    fun `categorias das receitas`() {
        db.sql("INSERT INTO recipe_category (id, name) VALUES ('$SOBREMESAS', 'Sobremesas')")
        db.rejects("23505", "INSERT INTO recipe_category (name) VALUES ('sobremesas')")
        db.rejects("23514", "INSERT INTO recipe_category (name) VALUES ('  ')")
        db.sql("INSERT INTO recipe (id, name, category_id) VALUES ('$RECEITA', 'Arroz doce', '$SOBREMESAS')")
        db.rejects("23503", "INSERT INTO recipe (name, category_id) VALUES ('Leite-creme', '$RECEITA')")

        // Apagar a categoria deixa a receita sem ela
        db.sql("DELETE FROM recipe_category WHERE id = '$SOBREMESAS'")
        assertNull(db.value("SELECT category_id FROM recipe WHERE id = '$RECEITA'"))
    }

    @Test
    fun `ingrediente sem quantidade não tem unidade`() {
        db.sql("INSERT INTO recipe (id, name) VALUES ('$RECEITA', 'Frango assado com tomilho')")
        db.sql("INSERT INTO recipe_ingredient (recipe_id, product_id, qty, unit_id) VALUES ('$RECEITA', '$TOMILHO', 2, $GRAMA)")
        db.rejects("23514", "INSERT INTO recipe_ingredient (recipe_id, product_id, unit_id) VALUES ('$RECEITA', '$TOMILHO', $GRAMA)")
    }

    @Test
    fun `plano rotativo`() {
        db.sql("INSERT INTO recipe (id, name, servings) VALUES ('$RECEITA', 'Frango assado com tomilho', 4)")
        db.sql("INSERT INTO meal_slot (id, name) VALUES ('$JANTAR', 'Jantar')")

        db.rejects("23514", "INSERT INTO meal_rotation (name, week_count, starts_on) VALUES ('Terça', 2, DATE '2026-12-01')")
        db.sql(
            """
            INSERT INTO meal_rotation (id, name, week_count, starts_on, ends_on)
            VALUES ('$INVERNO', 'Inverno', 3, DATE '2026-11-30', DATE '2027-03-01')
            """,
        )
        db.rejects("23P01", "INSERT INTO meal_rotation (name, week_count, starts_on) VALUES ('Sobreposta', 2, DATE '2027-02-22')")
        db.sql("INSERT INTO meal_rotation (name, week_count, starts_on) VALUES ('Primavera', 2, DATE '2027-03-01')")

        db.sql(
            """
            INSERT INTO meal_rotation_entry (rotation_id, week_count, week_index, weekday, slot_id, kind, recipe_id, servings)
            VALUES ('$INVERNO', 3, 2, 3, '$JANTAR', 'recipe', '$RECEITA', 4)
            """,
        )
        // Semana fora do ciclo, week_count diferente do da rotação, receita sem porções
        db.rejects(
            "23514",
            "INSERT INTO meal_rotation_entry (rotation_id, week_count, week_index, weekday, slot_id, kind, note) " +
                "VALUES ('$INVERNO', 3, 3, 1, '$JANTAR', 'note', 'x')",
        )
        db.rejects(
            "23503",
            "INSERT INTO meal_rotation_entry (rotation_id, week_count, week_index, weekday, slot_id, kind, note) " +
                "VALUES ('$INVERNO', 2, 0, 1, '$JANTAR', 'note', 'x')",
        )
        db.rejects(
            "23514",
            "INSERT INTO meal_rotation_entry (rotation_id, week_count, week_index, weekday, slot_id, kind, recipe_id) " +
                "VALUES ('$INVERNO', 3, 0, 1, '$JANTAR', 'recipe', '$RECEITA')",
        )
        // Encolher o ciclo com entradas na semana C; apagar uma receita usada no plano
        db.rejects("23514", "UPDATE meal_rotation SET week_count = 2 WHERE id = '$INVERNO'")
        db.rejects("23503", "DELETE FROM recipe WHERE id = '$RECEITA'")

        db.sql("INSERT INTO meal_override (on_date, slot_id) VALUES (DATE '2026-12-24', '$JANTAR')")
        db.rejects("23505", "INSERT INTO meal_override (on_date, slot_id) VALUES (DATE '2026-12-24', '$JANTAR')")
    }

    @Test
    fun `uma refeição fica feita por um só batch por desfazer`() {
        db.sql("INSERT INTO recipe (id, name, servings) VALUES ('$RECEITA', 'Frango assado com tomilho', 4)")
        db.sql("INSERT INTO meal_slot (id, name) VALUES ('$JANTAR', 'Jantar')")
        db.sql("INSERT INTO stock_batch (id, recipe_id, meal_date, meal_slot_id) VALUES ('$BATCH', '$RECEITA', DATE '2026-12-01', '$JANTAR')")

        // A refeição implica a data; outro batch para a mesma refeição só depois de desfazer o primeiro.
        db.rejects("23514", "INSERT INTO stock_batch (recipe_id, meal_slot_id) VALUES ('$RECEITA', '$JANTAR')")
        db.rejects("23505", "INSERT INTO stock_batch (recipe_id, meal_date, meal_slot_id) VALUES ('$RECEITA', DATE '2026-12-01', '$JANTAR')")
        db.sql("UPDATE stock_batch SET undone_at = now() WHERE id = '$BATCH'")
        db.sql("INSERT INTO stock_batch (recipe_id, meal_date, meal_slot_id) VALUES ('$RECEITA', DATE '2026-12-01', '$JANTAR')")

        // Apagar a refeição do dia deixa os batches, já sem refeição.
        db.sql("DELETE FROM meal_slot WHERE id = '$JANTAR'")
        assertEquals(2L, db.long("SELECT count(*) FROM stock_batch WHERE meal_slot_id IS NULL AND meal_date IS NOT NULL"))
    }

    @Test
    fun `uma variedade tem um pai sem pai, com a mesma dimensão e o mesmo modo`() {
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, profile_key) VALUES ('$BATATA', 'Batata', 'mass', $GRAMA, 'whole')")
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, parent_id) VALUES ('$BATATA_ROXA', 'Roxa', 'mass', $GRAMA, '$BATATA')")

        // Um só nível; a mesma dimensão e o mesmo modo
        db.rejects("23503", "INSERT INTO product (name, dimension, display_unit_id, parent_id) VALUES ('Neta', 'mass', $GRAMA, '$BATATA_ROXA')")
        db.rejects("23503", "INSERT INTO product (name, dimension, display_unit_id, parent_id) VALUES ('Batata à unidade', 'count', $GRAMA, '$BATATA')")
        db.rejects(
            "23503",
            "INSERT INTO product (name, dimension, stock_mode, display_unit_id, parent_id) VALUES ('Batata há', 'mass', 'presence', $GRAMA, '$BATATA')",
        )
        // Um pai com variedades não passa a variedade, nem muda sozinho de dimensão
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, profile_key) VALUES ('$TUBERCULO', 'Tubérculo', 'mass', $GRAMA, 'whole')")
        db.rejects("23503", "UPDATE product SET parent_id = '$TUBERCULO' WHERE id = '$BATATA'")
        db.rejects("23503", "UPDATE product SET dimension = 'count' WHERE id = '$BATATA'")
        // Pai de si próprio: deixaria de ser uma raiz
        db.rejects("23503", "UPDATE product SET parent_id = id WHERE id = '$TUBERCULO'")

        // A família muda de uma vez, num só UPDATE
        db.sql("UPDATE product SET dimension = 'count' WHERE id IN ('$BATATA', '$BATATA_ROXA')")
        assertEquals("count", db.value("SELECT dimension::text FROM product WHERE id = '$BATATA_ROXA'"))

        // O pai só se apaga depois de soltar as variedades, que levam o perfil que seguiam
        db.rejects("23503", "DELETE FROM product WHERE id = '$BATATA'")
        db.sql("UPDATE product SET parent_id = NULL, profile_key = 'whole' WHERE id = '$BATATA_ROXA'")
        db.sql("DELETE FROM product WHERE id = '$BATATA'")
    }

    @Test
    fun `um produto sem pai tem sempre perfil e uma variedade pode seguir o do pai`() {
        db.rejects("23514", "INSERT INTO product (name, dimension, display_unit_id) VALUES ('Batata', 'mass', $GRAMA)")
        db.rejects("23514", "UPDATE product SET profile_key = NULL WHERE id = '$LEITE'")
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, profile_key) VALUES ('$BATATA', 'Batata', 'mass', $GRAMA, 'whole')")
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, parent_id) VALUES ('$BATATA_ROXA', 'Roxa', 'mass', $GRAMA, '$BATATA')")
        // Ao sair do pai, precisa de um perfil seu
        db.rejects("23514", "UPDATE product SET parent_id = NULL WHERE id = '$BATATA_ROXA'")
    }

    @Test
    fun `uma variedade não tem categoria`() {
        db.sql("INSERT INTO product (id, name, dimension, display_unit_id, profile_key) VALUES ('$BATATA', 'Batata', 'mass', $GRAMA, 'whole')")
        db.rejects(
            "23514",
            "INSERT INTO product (name, dimension, display_unit_id, parent_id, category_id) VALUES ('Roxa', 'mass', $GRAMA, '$BATATA', '$LATICINIOS')",
        )
    }

    @Test
    fun `categorias em árvore`() {
        db.sql("INSERT INTO category (id, name, parent_id) VALUES ('$QUEIJOS', 'Queijos', '$LATICINIOS')")
        db.rejects("23514", "UPDATE category SET parent_id = id WHERE id = '$LATICINIOS'")
        // O serviço passa as filhas para a categoria de cima antes de apagar
        db.rejects("23503", "DELETE FROM category WHERE id = '$LATICINIOS'")
        // A unidade sugerida precisa da dimensão
        db.rejects("23514", "UPDATE category SET display_unit_id = $GRAMA WHERE id = '$QUEIJOS'")
        db.sql("UPDATE category SET dimension = 'mass', display_unit_id = $GRAMA, stock_mode = 'quantity', profile_key = 'chilled' WHERE id = '$QUEIJOS'")
    }

    @Test
    fun `regras de validade`() {
        db.sql("INSERT INTO due_rule (product_id, event, days) VALUES ('$LEITE', 'open', 4), ('$OVOS', 'open', NULL)")

        // Só os produtos têm regras, e uma por produto e evento
        db.rejects("23502", "INSERT INTO due_rule (event, days) VALUES ('ambient', 7)")
        db.rejects("23505", "INSERT INTO due_rule (product_id, event, days) VALUES ('$LEITE', 'open', 3)")
        db.rejects("23514", "INSERT INTO due_rule (product_id, event, days) VALUES ('$OVOS', 'ambient', -1)")

        // Apagar o produto apaga as dele
        db.sql("DELETE FROM product WHERE id = '$LEITE'")
        assertEquals(1L, db.long("SELECT count(*) FROM due_rule"))
        assertEquals("due_rule", db.value("SELECT string_agg(DISTINCT entity, ',' ORDER BY entity) FROM sync_tombstone WHERE entity LIKE '%_rule'"))
    }

    @Test
    fun `as chaves de perfil da casa e as instruções das embalagens`() {
        for (profile in Profiles.all) {
            db.sql("UPDATE category SET profile_key = '${profile.key}' WHERE id = '$LATICINIOS'")
        }
        db.rejects("23514", "UPDATE category SET profile_key = 'outro' WHERE id = '$LATICINIOS'")
        db.rejects("23514", "UPDATE product SET profile_key = '' WHERE id = '$LEITE'")
        db.rejects("23514", "UPDATE product_barcode SET profile_key = '???' WHERE id = '$MIMOSA'")
        db.rejects("23514", "UPDATE product_barcode SET after_open_hours = 0 WHERE id = '$MIMOSA'")
        db.rejects("23514", "UPDATE product_barcode SET after_thaw_hours = -1 WHERE id = '$MIMOSA'")
        db.rejects("23514", "UPDATE product_barcode SET opening_qty = 0 WHERE id = '$MIMOSA'")
        db.rejects("23514", "UPDATE product_barcode SET opening_qty = -100 WHERE id = '$MIMOSA'")
        db.rejects("23514", "UPDATE product_barcode SET opening_qty = 300 WHERE id = '$MIMOSA'")
        db.rejects("23514", "UPDATE product_barcode SET pack_qty = NULL, opening_qty = 250 WHERE id = '$MIMOSA'")
        db.sql("UPDATE product_barcode SET opening_qty = 250, after_open_hours = 24 WHERE id = '$MIMOSA'")
    }

    @Test
    fun `o lote distingue a precisão da data e conserva instantes de abertura coerentes`() {
        db.sql("INSERT INTO stock_lot (id, product_id, stock_mode, storage, qty) VALUES ('$LOTE', '$LEITE', 'quantity', 'ambient', 1000)")
        fun reject(change: String) = db.rejects("23514", "UPDATE stock_lot SET $change WHERE id = '$LOTE'")

        reject("label_kind = 'use_by'")
        reject("label_date = current_date")
        reject("label_date = current_date, label_precision = 'month', label_kind = 'use_by'")
        reject("label_date = current_date, label_precision = 'year'")
        reject("label_date = current_date, label_precision = 'week', label_kind = 'best_before'")
        reject("opened_at = now()")
        reject("opening_unknown = true, opened_on = current_date")
        reject("preservation_issue = 'outro'")
        // A descongelação já não se confirma (V12)
        reject("preservation_issue = 'thawing'")
        reject("due_reason = 'outro'")
        reject("due_reason = 'legacy'")
        reject("profile_key = 'outro'")
        for (field in listOf("after_open_hours", "after_thaw_hours", "opening_qty")) reject("$field = 0")
        for (field in listOf("purchase_review_days", "open_review_days", "freeze_review_days", "thaw_review_days")) reject("$field = -1")
        db.sql(
            """
            UPDATE stock_lot SET label_date = DATE '2027-01-31', label_precision = 'month', label_kind = 'best_before',
                opened_on = current_date, opened_at = now(),
                thaw_started_at = now() - interval '1 minute', open_review_days = 0
            WHERE id = '$LOTE'
            """,
        )
    }

    @Test
    fun `o sítio de um lote`() {
        // Um de três, e nunca falta
        db.sql("INSERT INTO stock_lot (id, product_id, stock_mode, storage, qty) VALUES ('$LOTE', '$LEITE', 'quantity', 'fridge', 1000)")
        db.rejects("23502", "INSERT INTO stock_lot (product_id, stock_mode, qty) VALUES ('$LEITE', 'quantity', 1000)")
        db.rejects("23502", "UPDATE stock_lot SET storage = NULL WHERE id = '$LOTE'")
        db.rejects("22P02", "UPDATE stock_lot SET storage = 'cave' WHERE id = '$LOTE'")

        // A validade é por sítio e depois de aberto
        db.sql("INSERT INTO due_rule (product_id, event, days) VALUES ('$OVOS', 'ambient', 30), ('$OVOS', 'fridge', 45), ('$OVOS', 'freezer', NULL)")
        db.rejects("22P02", "INSERT INTO due_rule (product_id, event, days) VALUES ('$OVOS', 'purchase', 30)")
    }

    @Test
    fun `unidades`() {
        db.rejects(
            "23505",
            "INSERT INTO unit (code, name, dimension, to_base, is_base, is_system) VALUES ('oz', 'onça', 'mass', 1, true, true)",
        )
        db.rejects("23514", "INSERT INTO unit (name, dimension) VALUES ('pacote', 'count')")
        db.sql("INSERT INTO unit (name, name_plural) VALUES ('pacote', 'pacotes')")
        db.rejects("23505", "INSERT INTO unit (name) VALUES ('Pacote')")
    }

    private companion object {
        const val LATICINIOS = "01900000-0000-7000-8000-000000000001"
        const val LEITE = "01900000-0000-7000-8000-000000000010"
        const val OVOS = "01900000-0000-7000-8000-000000000011"
        const val TOMILHO = "01900000-0000-7000-8000-000000000012"
        const val MIMOSA = "01900000-0000-7000-8000-000000000020"
        const val AGROS = "01900000-0000-7000-8000-000000000021"
        const val OVOS_DUZIA = "01900000-0000-7000-8000-000000000022"
        const val CONTINENTE = "01900000-0000-7000-8000-000000000040"
        const val LISTA_CONTINENTE = "01900000-0000-7000-8000-000000000050"
        const val LISTA_LIDL = "01900000-0000-7000-8000-000000000051"
        const val ITEM_LEITE = "01900000-0000-7000-8000-000000000055"
        const val UTILIZADOR = "01900000-0000-7000-8000-000000000060"
        const val TOKEN = "01900000-0000-7000-8000-000000000061"
        const val BATCH = "01900000-0000-7000-8000-000000000070"
        const val LOTE = "01900000-0000-7000-8000-000000000071"
        const val RECEITA = "01900000-0000-7000-8000-000000000080"
        const val SOBREMESAS = "01900000-0000-7000-8000-000000000081"
        const val JANTAR = "01900000-0000-7000-8000-000000000090"
        const val INVERNO = "01900000-0000-7000-8000-0000000000a0"
        const val BATATA = "01900000-0000-7000-8000-0000000000b0"
        const val BATATA_ROXA = "01900000-0000-7000-8000-0000000000b1"
        const val TUBERCULO = "01900000-0000-7000-8000-0000000000b2"
        const val QUEIJOS = "01900000-0000-7000-8000-0000000000b3"

        const val GRAMA = "(SELECT id FROM unit WHERE code = 'g')"
        const val LITRO = "(SELECT id FROM unit WHERE code = 'l')"

        fun javax.sql.DataSource.seedCatalog() = transaction(
            "INSERT INTO category (id, name) VALUES ('$LATICINIOS', 'Laticínios')",
            "INSERT INTO store (id, name) VALUES ('$CONTINENTE', 'Continente')",
            """
            INSERT INTO product (id, name, dimension, display_unit_id, category_id, profile_key)
            VALUES ('$LEITE', 'Leite meio-gordo', 'volume', $LITRO, '$LATICINIOS', 'after_open')
            """,
            "INSERT INTO due_rule (product_id, event, days) VALUES ('$LEITE', 'fridge', 90)",
            """
            INSERT INTO product_barcode (id, product_id, code, brand, pack_qty) VALUES
                ('$MIMOSA', '$LEITE', '5601234000001', 'Mimosa', 1000),
                ('$AGROS', '$LEITE', '5601234000002', 'Agros', 1000)
            """,
            "INSERT INTO product (id, name, dimension, display_unit_id, profile_key) VALUES ('$OVOS', 'Ovos', 'count', (SELECT id FROM unit WHERE code = 'pc'), 'chilled')",
            "INSERT INTO product_barcode (id, product_id, code, pack_qty) VALUES ('$OVOS_DUZIA', '$OVOS', '5609999000006', 12)",
            "INSERT INTO product_unit (product_id, unit_id, unit_qty, base_qty) VALUES ('$OVOS', $GRAMA, 60, 1)",
            """
            INSERT INTO product (id, name, dimension, stock_mode, keep_in_stock, display_unit_id, profile_key)
            VALUES ('$TOMILHO', 'Tomilho seco', 'mass', 'presence', true, $GRAMA, 'pantry')
            """,
            """
            INSERT INTO shopping_list (id, name, store_id) VALUES
                ('$LISTA_CONTINENTE', 'Continente', '$CONTINENTE'),
                ('$LISTA_LIDL', 'Lidl', NULL)
            """,
        )
    }
}
