/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.combat;

public enum CrystalPlacementKind {
   NONE,
   RAYTRACE,
   OBSIDIAN,
   NON_PLAYER;

   static CrystalPlacementKind forVisibility(boolean visible) {
      return visible ? NONE : RAYTRACE;
   }

}
