/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.api

interface TazunaAPI {
    companion object {
        private var instance: TazunaAPI? = null

        fun getInstance(): TazunaAPI {
            return checkNotNull(instance) { "TazunaAPI is not initialized" }
        }

        fun setInstance(api: TazunaAPI) {
            instance = api
        }
    }
}
