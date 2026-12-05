package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.watabou.noosa.Group;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class NativeMoveStepPreflightTest {

    @Test
    public void missingSpriteIsRejected() {
        assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_SPRITE_UNAVAILABLE,
                NativeMoveStepPreflight.validateSprite(new RemoteHero()));
    }

    @Test
    public void detachedSpriteIsRejected() {
        RemoteHero actor = new RemoteHero();
        CharSprite sprite = linkedSprite(actor);
        sprite.parent = null;

        assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_SPRITE_UNAVAILABLE,
                NativeMoveStepPreflight.validateSprite(actor));
    }

    @Test
    public void deadOrDestroyedSpriteIsRejected() {
        RemoteHero actor = new RemoteHero();
        CharSprite sprite = linkedSprite(actor);
        sprite.alive = false;

        assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_SPRITE_UNAVAILABLE,
                NativeMoveStepPreflight.validateSprite(actor));

        sprite.alive = true;
        sprite.exists = false;
        assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_SPRITE_UNAVAILABLE,
                NativeMoveStepPreflight.validateSprite(actor));
    }

    @Test
    public void spriteLinkedToDifferentRemoteHeroIsRejected() {
        RemoteHero actor = new RemoteHero();
        CharSprite sprite = linkedSprite(actor);
        sprite.ch = new RemoteHero();

        assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_SPRITE_UNAVAILABLE,
                NativeMoveStepPreflight.validateSprite(actor));
    }

    @Test
    public void alreadyMovingSpriteIsRejected() {
        RemoteHero actor = new RemoteHero();
        CharSprite sprite = linkedSprite(actor);
        sprite.isMoving = true;

        assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_SPRITE_MOVING,
                NativeMoveStepPreflight.validateSprite(actor));
    }

    @Test
    public void liveLinkedStationarySpriteInSceneGroupIsAccepted() {
        RemoteHero actor = new RemoteHero();
        linkedSprite(actor);

        assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.validateSprite(actor));
    }

    private static CharSprite linkedSprite(RemoteHero actor) {
        CharSprite sprite = new CharSprite();
        sprite.ch = actor;
        actor.sprite = sprite;
        new Group().add(sprite);
        return sprite;
    }
}
