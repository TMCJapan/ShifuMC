package dev.shifu.event;

import com.destroystokyo.paper.profile.CraftPlayerProfile;
import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.mojang.authlib.GameProfileRepository;
import com.destroystokyo.paper.event.profile.LookupProfileEvent;
import com.destroystokyo.paper.event.profile.PreLookupProfileEvent;
import com.google.common.collect.Sets;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.ProfileLookupCallback;
import java.util.Set;

/**
 * PreLookupProfileEvent と LookupProfileEvent。名前からプロフィールを引くとき(GameProfileCache や Bukkit.getOfflinePlayer など)。
 * Paper の PaperGameProfileRepository を、vanilla の照会({@code createProfileRepository} が返したもの)に委ねる形に写した。
 * Paper は認証サービスごと子クラスに替えるが、vanilla の構築を包むと公開鍵の取得が 2 回走るので、照会だけを包む。
 * イベントの中身は Paper のクラスのままで、組み立てるのは登録があるときだけ。登録が無いときと、Bukkit のサーバーができる前
 * (online-mode で旧形式の ops.txt などを変換する DedicatedServer.convertOldUsers。PreLookupProfileEvent の構築子が
 * Bukkit.isPrimaryThread を呼ぶ)は、vanilla の照会へそのまま委ねる。
 *
 * <p>読んだ位置(Paper 1.21.8): paper-server/src/main/java/com/destroystokyo/paper/profile/PaperGameProfileRepository.java
 */
public final class ProfileLookups implements GameProfileRepository {

    private final GameProfileRepository delegate;
    private ProfileLookups(final GameProfileRepository delegate) {
        this.delegate = delegate;
    }

    /** vanilla の照会を包む。認証サービスから照会を作る式(Services.create など)を包む規則が呼ぶ。 */
    public static GameProfileRepository wrap(final GameProfileRepository vanilla) {
        return new ProfileLookups(vanilla);
    }

    @Override
    public void findProfilesByNames(String[] names, ProfileLookupCallback callback) {
        if (org.bukkit.Bukkit.getServer() == null || !EventGuard.listening(PreLookupProfileEvent.class)) {
            this.delegate.findProfilesByNames(names, afterLookup(callback));
            return;
        }

        Set<String> unfoundNames = Sets.newHashSet();
        for (String name : names) {
            PreLookupProfileEvent event = new PreLookupProfileEvent(name);
            event.callEvent();
            if (event.getUUID() != null) {
                // Plugin provided UUID, we can skip network call.
                GameProfile gameprofile = new GameProfile(event.getUUID(), name);
                // We might even have properties!
                Set<ProfileProperty> profileProperties = event.getProfileProperties();
                if (!profileProperties.isEmpty()) {
                    for (ProfileProperty property : profileProperties) {
                        gameprofile.getProperties().put(property.getName(), CraftPlayerProfile.asAuthlib(property));
                    }
                }
                callback.onProfileLookupSucceeded(gameprofile);
            } else {
                unfoundNames.add(name);
            }
        }

        // Some things were not found.... Proceed to look up.
        if (!unfoundNames.isEmpty()) {
            String[] namesArr = unfoundNames.toArray(new String[unfoundNames.size()]);
            this.delegate.findProfilesByNames(namesArr, afterLookup(callback));
        }
    }

    /** 名前 1 つの照会。この版の Paper は上書きしていない(親のまま、イベントは出さない)ので、vanilla に委ねるだけ。 */
    @Override
    public java.util.Optional<GameProfile> findProfileByName(final String name) {
        return this.delegate.findProfileByName(name);
    }

    /** 照会が済んだあとの LookupProfileEvent。サーバーができる前と登録が無いときは、渡された callback をそのまま返す。 */
    private static ProfileLookupCallback afterLookup(final ProfileLookupCallback callback) {
        if (org.bukkit.Bukkit.getServer() == null || !EventGuard.listening(LookupProfileEvent.class)) {
            return callback;
        }

        return new PreProfileLookupCallback(callback);
    }

    private record PreProfileLookupCallback(ProfileLookupCallback callback) implements ProfileLookupCallback {
        @Override
        public void onProfileLookupSucceeded(GameProfile gameProfile) {
            PlayerProfile from = CraftPlayerProfile.asBukkitMirror(gameProfile);
            new LookupProfileEvent(from).callEvent();
            this.callback.onProfileLookupSucceeded(gameProfile);
        }

        @Override
        public void onProfileLookupFailed(final String profileName, final Exception exception) {
            this.callback.onProfileLookupFailed(profileName, exception);
        }
    }
}
