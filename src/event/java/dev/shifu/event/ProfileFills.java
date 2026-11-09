package dev.shifu.event;

import com.destroystokyo.paper.profile.CraftPlayerProfile;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.destroystokyo.paper.event.profile.FillProfileEvent;
import com.destroystokyo.paper.event.profile.PreFillProfileEvent;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;

import java.util.Map;

/**
 * PreFillProfileEvent と FillProfileEvent。プロフィールの中身(skin など)を取るとき(頭のブロックや PlayerProfile.complete など)。
 * Paper の PaperMinecraftSessionService を、vanilla のセッションサービス({@code createMinecraftSessionService} が返したもの)に
 * 委ねる形に写した。Paper は認証サービスごと子クラスに替えるが、vanilla の構築を包むと認証サービスが 2 回作られるので、
 * セッションサービスだけを包む。Paper が上書きしていないメソッドは委ねるだけ。イベントの出し方は Paper のクラスのまま。
 *
 * <p>読んだ位置(Paper 1.19.1): Paper-Server の HEAD:src/main/java/com/destroystokyo/paper/profile/PaperMinecraftSessionService.java
 */
public final class ProfileFills implements MinecraftSessionService {

    private final MinecraftSessionService delegate;

    private ProfileFills(final MinecraftSessionService delegate) {
        this.delegate = delegate;
    }

    /** vanilla のセッションサービスを包む。認証サービスからセッションサービスを作る式を包む規則が呼ぶ。 */
    public static MinecraftSessionService wrap(final MinecraftSessionService vanilla) {
        return new ProfileFills(vanilla);
    }

    @Override
    public Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> getTextures(GameProfile profile, boolean requireSecure) {
        return this.delegate.getTextures(profile, requireSecure);
    }

    @Override
    public GameProfile fillProfileProperties(GameProfile profile, boolean requireSecure) {
        CraftPlayerProfile playerProfile = (CraftPlayerProfile) CraftPlayerProfile.asBukkitMirror(profile);
        new PreFillProfileEvent(playerProfile).callEvent();
        profile = playerProfile.getGameProfile();
        if (profile.isComplete() && profile.getProperties().containsKey("textures")) {
            return profile;
        }
        GameProfile gameProfile = this.delegate.fillProfileProperties(profile, requireSecure);
        new FillProfileEvent(CraftPlayerProfile.asBukkitMirror(gameProfile)).callEvent();
        return gameProfile;
    }

    /** Paper は上書きしていない(親のまま)ので、vanilla に委ねるだけ。 */
    @Override
    public void joinServer(final com.mojang.authlib.GameProfile p0, final java.lang.String p1, final java.lang.String p2) throws com.mojang.authlib.exceptions.AuthenticationException {
        this.delegate.joinServer(p0, p1, p2);
    }

    /** Paper は上書きしていない(親のまま)ので、vanilla に委ねるだけ。 */
    @Override
    public com.mojang.authlib.GameProfile hasJoinedServer(final com.mojang.authlib.GameProfile p0, final java.lang.String p1, final java.net.InetAddress p2) throws com.mojang.authlib.exceptions.AuthenticationUnavailableException {
        return this.delegate.hasJoinedServer(p0, p1, p2);
    }

    /** Paper は上書きしていない(親のまま)ので、vanilla に委ねるだけ。 */
    @Override
    public java.lang.String getSecurePropertyValue(final com.mojang.authlib.properties.Property p0) throws com.mojang.authlib.minecraft.InsecurePublicKeyException {
        return this.delegate.getSecurePropertyValue(p0);
    }
}
