/*
 * Shattered Pixel Dungeon
 * Multiplayer Survival terminal results.
 */
package com.shatteredpixel.shatteredpixeldungeon.windows;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerManager;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;

/** Presents a validated, server-authored Survival result exactly once per session. */
public final class WndSurvivalResult extends WndOptions {

    private WndSurvivalResult(String resultJson, String localPlayerId) {
        super(Messages.get("survival_result_title"),
                buildMessage(resultJson, localPlayerId),
                Messages.get("survival_result_close"));
    }

    public static void showIfNeeded() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!GameScene.hasActiveScene() || manager.getGameMode() == null
                || !"SURVIVAL".equals(manager.getGameMode().getModeName())) return;
        String resultJson = manager.getMatchResultJson();
        if (resultJson == null || !manager.claimMatchResultPresentation()) return;
        GameScene.show(new WndSurvivalResult(resultJson, manager.getLocalPlayerId()));
    }

    private static String buildMessage(String resultJson, String localPlayerId) {
        JsonValue result;
        try {
            result = new JsonReader().parse(resultJson);
        } catch (RuntimeException malformedResult) {
            return Messages.get("survival_result_unavailable");
        }
        if (result == null || !result.isObject()) return Messages.get("survival_result_unavailable");

        String reason = stringValue(result.get("reason"));
        String winnerId = stringValue(result.get("winnerId"));
        int maxDepth = intValue(result.get("maxDepth"));
        int totalMobs = intValue(result.get("totalMobsDefeated"));

        StringBuilder body = new StringBuilder(256);
        body.append("DEPTH_LIMIT_REACHED".equals(reason)
                ? Messages.get("survival_result_depth_limit")
                : Messages.get("survival_result_eliminated"));
        body.append('\n').append(Messages.get("survival_result_depth"))
                .append(": ").append(maxDepth);
        body.append('\n').append(Messages.get("survival_result_mobs"))
                .append(": ").append(totalMobs);
        body.append('\n').append(Messages.get("survival_result_winner")).append(": ")
                .append(winnerId != null && winnerId.equals(localPlayerId)
                        ? Messages.get("survival_result_you") : displayPlayerId(winnerId));
        body.append('\n').append(Messages.get("survival_result_scores"));

        JsonValue scores = result.get("scores");
        int rank = 1;
        if (scores != null && scores.isArray()) {
            for (JsonValue row = scores.child; row != null; row = row.next) {
                String playerId = stringValue(row.get("playerId"));
                String playerName = playerId != null && playerId.equals(localPlayerId)
                        ? Messages.get("survival_result_you") : displayPlayerId(playerId);
                body.append('\n').append(rank++).append(". ").append(playerName)
                        .append(" - ").append(intValue(row.get("score"))).append(' ')
                        .append(Messages.get("survival_result_points"))
                        .append(" (").append(intValue(row.get("kills"))).append(' ')
                        .append(Messages.get("survival_result_kills")).append(", ")
                        .append(intValue(row.get("deaths"))).append(' ')
                        .append(Messages.get("survival_result_deaths")).append(')');
            }
        }
        return body.toString();
    }

    private static String displayPlayerId(String playerId) {
        if (playerId == null || playerId.isEmpty()) return Messages.get("survival_result_player");
        return playerId.length() > 8 ? playerId.substring(0, 8) : playerId;
    }

    private static String stringValue(JsonValue value) {
        return value != null && value.isString() ? value.asString() : null;
    }

    private static int intValue(JsonValue value) {
        return value != null && value.isNumber() && value.asDouble() >= 0
                && value.asDouble() <= Integer.MAX_VALUE
                && value.asDouble() == Math.floor(value.asDouble()) ? value.asInt() : 0;
    }
}