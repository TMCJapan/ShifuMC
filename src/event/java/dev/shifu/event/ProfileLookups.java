package dev.shifu.event;

import com.destroystokyo.paper.profile.CraftPlayerProfile;
import com.destroystokyo.paper.profile.PlayerProfile;
// @..1.21.8
import com.destroystokyo.paper.profile.ProfileProperty;
// @end
import com.mojang.authlib.GameProfileRepository;
import com.destroystokyo.paper.event.profile.LookupProfileEvent;
import com.destroystokyo.paper.event.profile.PreLookupProfileEvent;
import com.google.common.collect.Sets;
// @..1.20.1
import com.mojang.authlib.Agent;
// @..1.21.8
import com.mojang.authlib.GameProfile;
// @end
import com.mojang.authlib.ProfileLookupCallback;
// @26.3..
import com.mojang.authlib.services.response.NameAndId;
// @1.21.9..26.2
import com.mojang.authlib.yggdrasil.response.NameAndId;
// @1.21.9..
import java.util.Optional;
// @..1.20.1

// @end
import java.util.Set;
// @1.21.9..
import java.util.UUID;
// @..1.15.2,1.20.2..

// @end
/**
 * PreLookupProfileEvent と LookupProfileEvent。名前からプロフィールを引くとき(GameProfileCache や Bukkit.getOfflinePlayer など)。
 * Paper の PaperGameProfileRepository を、vanilla の照会({@code createProfileRepository} が返したもの)に委ねる形に写した。
 * Paper は認証サービスごと子クラスに替えるが、vanilla の構築を包むと公開鍵の取得が 2 回走るので、照会だけを包む。
 * イベントの中身は Paper のクラスのままで、組み立てるのは登録があるときだけ。登録が無いときと、Bukkit のサーバーができる前
 * (online-mode で旧形式の ops.txt などを変換する DedicatedServer.convertOldUsers。PreLookupProfileEvent のコンストラクタが
 * Bukkit.isPrimaryThread を呼ぶ)は、vanilla の照会へそのまま委ねる。
 *
 */
public final class ProfileLookups implements GameProfileRepository {

    private final GameProfileRepository delegate;

// ProfileLookups.ProfileLookups @..1.15.2,26.3..
    private ProfileLookups(final GameProfileRepository delegate) {
        this.delegate = delegate;
    }
// ProfileLookups.ProfileLookups @1.16.1..26.2
    private ProfileLookups(final GameProfileRepository delegate) {
        this.delegate = delegate;
    }

    /** vanilla の照会を包む。認証サービスから照会を作る式(Services.create など)を包む rule が呼ぶ。 */
    public static GameProfileRepository wrap(final GameProfileRepository vanilla) {
        return new ProfileLookups(vanilla);
    }

// ProfileLookups.findProfilesByNames @1.21.9..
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
                callback.onProfileLookupSucceeded(name, event.getUUID());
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

// ProfileLookups.findProfilesByNames @1.20.2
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
                // Plugin provided UUI, we can skip network call.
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

// ProfileLookups.findProfilesByNames @1.20.4..1.21.8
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

// ProfileLookups.findProfilesByNames @..1.20.1
    @Override
    public void findProfilesByNames(String[] names, Agent agent, ProfileLookupCallback callback) {
        if (org.bukkit.Bukkit.getServer() == null || !EventGuard.listening(PreLookupProfileEvent.class)) {
            this.delegate.findProfilesByNames(names, agent, afterLookup(callback));
            return;
        }

        Set<String> unfoundNames = Sets.newHashSet();
        for (String name : names) {
            PreLookupProfileEvent event = new PreLookupProfileEvent(name);
            event.callEvent();
            if (event.getUUID() != null) {
                // Plugin provided UUI, we can skip network call.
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
            this.delegate.findProfilesByNames(namesArr, agent, afterLookup(callback));
        }
    }

// ProfileLookups.findProfileByName @1.21.9..
    @Override
    public Optional<NameAndId> findProfileByName(final String name) {
        if (org.bukkit.Bukkit.getServer() == null || !EventGuard.listening(PreLookupProfileEvent.class)) {
            return this.delegate.findProfileByName(name);
        }

        PreLookupProfileEvent event = new PreLookupProfileEvent(name);
        event.callEvent();
        if (event.getUUID() != null) {
            // Plugin provided UUID, we can skip network call.
            return Optional.of(new NameAndId(event.getUUID(), name));
        }
        return this.delegate.findProfileByName(name);
    }

// ProfileLookups.findProfileByName @1.21.5..1.21.8
    /** 名前 1 つの照会。このバージョンの Paper は上書きしていない(親のまま、イベントは出さない)ので、vanilla に委ねるだけ。 */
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

// ProfileLookups.PreProfileLookupCallback @1.21.9..
    private record PreProfileLookupCallback(ProfileLookupCallback callback) implements ProfileLookupCallback {
        @Override
        public void onProfileLookupSucceeded(final String  profileName, final UUID profileId) {
            PlayerProfile from = new CraftPlayerProfile(profileId, profileName);
            new LookupProfileEvent(from).callEvent();
            this.callback.onProfileLookupSucceeded(profileName, profileId);
        }

        @Override
        public void onProfileLookupFailed(final String profileName, final Exception exception) {
            this.callback.onProfileLookupFailed(profileName, exception);
        }
    }

// ProfileLookups.PreProfileLookupCallback @1.20.2..1.21.8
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

// ProfileLookups.PreProfileLookupCallback @1.17..1.20.1
    private static class PreProfileLookupCallback implements ProfileLookupCallback {
        private final ProfileLookupCallback callback;

        PreProfileLookupCallback(ProfileLookupCallback callback) {
            this.callback = callback;
        }

        @Override
        public void onProfileLookupSucceeded(GameProfile gameProfile) {
            PlayerProfile from = CraftPlayerProfile.asBukkitMirror(gameProfile);
            new LookupProfileEvent(from).callEvent();
            callback.onProfileLookupSucceeded(gameProfile);
        }

        @Override
        public void onProfileLookupFailed(GameProfile gameProfile, Exception e) {
            callback.onProfileLookupFailed(gameProfile, e);
        }
    }

// ProfileLookups.PreProfileLookupCallback @..1.16.5
    private static class PreProfileLookupCallback implements ProfileLookupCallback {
        private final ProfileLookupCallback callback;

        PreProfileLookupCallback(ProfileLookupCallback callback) {
            this.callback = callback;
        }

        @Override
        public void onProfileLookupSucceeded(GameProfile gameProfile) {
            PlayerProfile from = CraftPlayerProfile.asBukkitMirror(gameProfile);
            new LookupProfileEvent(from).callEvent();
            this.callback.onProfileLookupSucceeded(gameProfile);
        }

        @Override
        public void onProfileLookupFailed(GameProfile gameProfile, Exception e) {
            this.callback.onProfileLookupFailed(gameProfile, e);
        }
    }
}
