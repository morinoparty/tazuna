/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat.model

import net.kyori.adventure.nbt.CompoundBinaryTag

/**
 * 以前のデータパックか MobBall で作られたボールの中身
 */
sealed interface MoripaBall {
    /** 何も入っていない */
    data object Empty : MoripaBall

    /**
     * モブが入っている
     *
     * @property entity モブの NBT。`id` と `DataVersion` を必ず含む
     */
    data class Filled(
        val entity: CompoundBinaryTag,
    ) : MoripaBall

    /**
     * モブが入っているはずだが、読み取れない。空として扱うと中身を失うため、区別する
     *
     * @property cause 読み取れなかった原因
     */
    data class Unreadable(
        val cause: Throwable,
    ) : MoripaBall
}
