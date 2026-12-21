package fr.citizen.carte.core;

import java.util.ArrayList;
import java.util.List;

/** Les cartes de base, créées dans cartes.json au premier démarrage. */
public final class Defauts {
    private Defauts() { }

    public static List<CarteDef> cartes() {
        List<CarteDef> l = new ArrayList<>();

        // ------------------------------------------------------------ Gaillius Yamato — Roi de Citizen
        String loreGaillius = """
                Fils de Rhéos Yamato, Gaillius a reçu la couronne de Citizen et, avec elle, le poids d'un royaume \
                encore marqué par les anciennes guerres. Depuis le château de la capitale, il gouverne avec \
                fermeté : il tient l'équilibre fragile entre la Couronne, les Dragonniers et les forces qui \
                rôdent au-delà des montagnes.

                Il ne prête aucune confiance aux Chasseurs de Dragon, dont l'appétit pour les trophées et les \
                richesses menace l'alliance scellée par son père. Sous son règne, la loi du royaume s'applique à \
                tous, des marchés de la capitale jusqu'aux terres les plus reculées.""";
        l.add(carte("gaillius_yamato_classique", "gaillius_yamato", "Gaillius Yamato", "Roi de Citizen", "Couronne de Citizen",
                Rarete.CLASSIQUE, 10,
                "Souverain de Citizen, Gaillius Yamato veille sur son peuple avec sagesse et détermination.",
                loreGaillius));
        l.add(carte("gaillius_yamato_rare", "gaillius_yamato", "Gaillius Yamato", "Roi de Citizen", "Couronne de Citizen",
                Rarete.RARE, 10,
                "Souverain de Citizen, Gaillius Yamato règne avec sagesse et détermination. Gardien de l'équilibre, "
                        + "il protège son peuple face aux ombres qui menacent le royaume.",
                loreGaillius));
        l.add(carte("gaillius_yamato_epique", "gaillius_yamato", "Gaillius Yamato", "Roi de Citizen", "Couronne de Citizen",
                Rarete.EPIQUE, 10,
                "Souverain de Citizen, Gaillius Yamato règne avec sagesse et détermination. Gardien de l'équilibre, "
                        + "il protège son peuple face aux ombres qui menacent le royaume.",
                loreGaillius));

        // ------------------------------------------------------------ Rhéos Yamato — Ancien Roi · Dragonnier
        String loreRheos = """
                Avant Gaillius, Rhéos Yamato porta la couronne de Citizen. Dragonnier lui-même, il fut le premier \
                roi à chevaucher aux côtés des dragons plutôt qu'à les combattre, et c'est sous son règne que fut \
                scellée l'alliance entre la Couronne et les Dragonniers.

                Son héritage façonne encore le royaume : les cieux de Citizen restent ouverts aux dragons tant que \
                cette alliance tient. Les Chasseurs de Dragon, eux, n'y ont jamais vu qu'un obstacle entre leurs \
                lames et les trésors qu'ils convoitent.""";
        l.add(carte("rheos_yamato_classique", "rheos_yamato", "Rhéos Yamato", "Ancien Roi · Dragonnier", "Dragonniers",
                Rarete.CLASSIQUE, 20,
                "Ancien Roi de Citizen et père du Roi, Rhéos Yamato fut un Dragonnier respecté, qui unit le royaume et "
                        + "les dragons, laissant un héritage de puissance et d'équilibre.",
                loreRheos));
        l.add(carte("rheos_yamato_rare", "rheos_yamato", "Rhéos Yamato", "Ancien Roi · Dragonnier", "Dragonniers",
                Rarete.RARE, 20,
                "Ancien Roi de Citizen et père du Roi, Rhéos Yamato fut un Dragonnier d'exception. Son règne scella une "
                        + "alliance durable avec les dragons et posa les fondations de la puissance du royaume.",
                loreRheos));
        l.add(carte("rheos_yamato_epique", "rheos_yamato", "Rhéos Yamato", "Ancien Roi · Dragonnier", "Dragonniers",
                Rarete.EPIQUE, 20,
                "Ancien Roi de Citizen et père du Roi, Rhéos Yamato fut un Dragonnier légendaire. Sous son règne, le "
                        + "royaume vécut une ère de puissance et d'alliance avec les dragons, façonnant l'héritage qui unit "
                        + "encore aujourd'hui la couronne et les cieux.",
                loreRheos));

        // ------------------------------------------------------------ Saphira — le Dragon Primordial
        String loreSaphira = """
                Bien avant les rois et les premières pierres du royaume, Saphira volait déjà au-dessus de ces \
                terres. Les anciens la nomment le Dragon Primordial : l'un des tout premiers êtres draconiques, \
                née quand le monde était encore jeune.

                Les Dragonniers la vénèrent comme la gardienne des équilibres anciens, et l'alliance scellée par \
                Rhéos Yamato porte, dit-on, sa bénédiction. On ne l'aperçoit que rarement, au repos dans les \
                clairières oubliées, ses écailles blanches parcourues d'éclairs bleutés. Ceux qui l'ont vue \
                n'en parlent qu'à voix basse.""";
        l.add(carte("saphira_classique", "saphira", "Saphira", "Le Dragon Primordial", "Dragons",
                Rarete.CLASSIQUE, 22,
                "Saphira est le Dragon Primordial, une créature légendaire, gardienne des équilibres anciens. Sa présence "
                        + "inspire le respect et rappelle la puissance des origines.",
                loreSaphira));
        l.add(carte("saphira_rare", "saphira", "Saphira", "Le Dragon Primordial", "Dragons",
                Rarete.RARE, 22,
                "Saphira est le Dragon Primordial, une créature légendaire, gardienne des équilibres anciens. Sa présence "
                        + "inspire le respect et rappelle la puissance des origines.",
                loreSaphira));
        l.add(carte("saphira_epique", "saphira", "Saphira", "Le Dragon Primordial", "Dragons",
                Rarete.EPIQUE, 22,
                "Saphira est le Dragon Primordial, l'un des premiers êtres draconiques à avoir foulé le monde. Gardienne des "
                        + "équilibres et source d'un pouvoir ancien, sa présence incarne la puissance, la sagesse et la mémoire des origines.",
                loreSaphira));

        // ------------------------------------------------------------ Harald Stormgard — Alpha des Dragonniers · Main du Roi
        String loreHarald = """
                Harald Stormgard commande les Dragonniers et siège au conseil comme Main du Roi. Là où Rhéos Yamato \
                avait scellé l'alliance avec les dragons, Harald la fait vivre chaque jour : il forme les cavaliers, \
                choisit les montures et répond de chaque dragon de la Couronne.

                Stratège patient, combattant redouté, il est lié au roi Gaillius par une loyauté que rien n'a jamais \
                ébranlée. On le dit le premier levé et le dernier couché au château, et rares sont les décisions du \
                Roi qui ne passent pas d'abord par sa table de guerre.""";
        l.add(carte("harald_stormgard_classique", "harald_stormgard", "Harald Stormgard", "Alpha des Dragonniers · Main du Roi", "Dragonniers",
                Rarete.CLASSIQUE, 25,
                "Commandant des Dragonniers et Main du Roi, Harald Stormgard est un stratège loyal, reconnu pour sa "
                        + "discipline, son expérience et sa maîtrise des dragons.",
                loreHarald));
        l.add(carte("harald_stormgard_rare", "harald_stormgard", "Harald Stormgard", "Alpha des Dragonniers · Main du Roi", "Dragonniers",
                Rarete.RARE, 25,
                "Commandant des Dragonniers et bras droit du Roi, Harald Stormgard est un stratège hors pair, lié à la "
                        + "Couronne par une loyauté absolue et une maîtrise des dragons.",
                loreHarald));
        l.add(carte("harald_stormgard_epique", "harald_stormgard", "Harald Stormgard", "Alpha des Dragonniers · Main du Roi", "Dragonniers",
                Rarete.EPIQUE, 25,
                "Alpha des Dragonniers et Main du Roi, Harald Stormgard est le bras droit indéfectible de la Couronne. "
                        + "Stratège, combattant et dompteur de dragons, il veille sur les intérêts du Roi et sur l'équilibre de Citizen.",
                loreHarald));

        // ------------------------------------------------------------ Gaillius Yamato & Harald Stormgard — Le Roi et la Main du Roi
        l.add(carte("gaillius_harald_epique", "gaillius_harald", "Gaillius Yamato & Harald Stormgard", "Le Roi et la Main du Roi", "Couronne de Citizen",
                Rarete.EPIQUE, 26,
                "Unis au service de la Couronne, Gaillius Yamato et Harald Stormgard veillent sur le royaume de Citizen. "
                        + "Le pouvoir royal et la loyauté de sa Main forment un rempart face aux menaces.",
                """
                On les voit rarement séparés. Le Roi décide, sa Main exécute ; mais derrière les portes du conseil, \
                Gaillius Yamato et Harald Stormgard débattent comme deux frères d'armes, chacun avec sa lame et \
                sa propre lumière : l'éclat bleu du Dragonnier, le feu rouge de la Couronne.

                Ensemble, ils ont tenu le royaume dans ses heures les plus sombres. Tant que le Roi et sa Main \
                marchent côte à côte, disent les habitants de la capitale, aucune menace ne franchira les \
                remparts de Citizen."""));

        // ------------------------------------------------------------ Gundam DeVauréal — Bâtisseur du Roi
        l.add(carte("gundam_devaureal_epique", "gundam_devaureal", "Gundam DeVauréal", "Bâtisseur du Roi", "Couronne de Citizen",
                Rarete.EPIQUE, 27,
                "Maître d'œuvre du Royaume, Gundam DeVauréal est le Bâtisseur du Roi. Visionnaire et rigoureux, il façonne "
                        + "les cités, les forteresses et les grands projets de Citizen, érigeant en pierre l'héritage de la Couronne.",
                """
                Chaque rempart de la capitale, chaque tour du château et chaque pont jeté au-dessus des rivières porte la \
                marque de Gundam DeVauréal. Nommé Bâtisseur du Roi, il dirige les chantiers de la Couronne, plans \
                déroulés sur les pierres encore tièdes du jour.

                Exigeant jusqu'à l'obsession, il ne laisse sortir de terre que ce qui doit traverser les siècles. \
                Pour lui, un royaume ne se mesure pas seulement à ses armées : il se lit dans la pierre qu'il laisse \
                à ceux qui viendront après."""));

        // ------------------------------------------------------------ Lilith Blossom — Constructrice du Royaume
        l.add(carte("lilith_blossom_epique", "lilith_blossom", "Lilith Blossom", "Constructrice du Royaume de Citizen", "Couronne de Citizen",
                Rarete.EPIQUE, 28,
                "Architecte et constructrice du Royaume, Lilith Blossom façonne Citizen pierre après pierre. Visionnaire, "
                        + "méthodique et passionnée, elle donne vie aux projets de la Couronne et bâtit un avenir durable pour le peuple.",
                """
                Là où Gundam DeVauréal dessine les grandes fortifications, Lilith Blossom fait naître les lieux où \
                vit le peuple : aqueducs, ponts, places et maisons de la capitale. Ses plans, couverts de notes \
                minutieuses, passent de chantier en chantier au rythme des grues.

                On la reconnaît de loin à sa chevelure rousse et à la fleur blanche qu'elle porte toujours. \
                Méthodique jusque dans les moindres détails, elle ne se contente jamais d'un bâtiment solide : \
                il doit aussi être beau, et servir ceux qui l'habiteront."""));

        // ------------------------------------------------------------ Le Chevalier Rose
        l.add(carte("chevalier_rose_epique", "chevalier_rose", "Le Chevalier Rose", "Un Chevalier pas comme les autres", "Couronne de Citizen",
                Rarete.EPIQUE, 29,
                "Vêtu d'un manteau rose, il défie les conventions et prouve que la vraie force ne réside pas dans la couleur, "
                        + "mais dans le courage, la loyauté et le cœur.",
                """
                Personne ne connaît le visage qui se cache sous son heaume. Dans les rues de la capitale, on se \
                moquait autrefois de son manteau rose et du cœur brodé sur son tabard ; on ne s'en moque plus \
                depuis qu'on l'a vu tenir seul une porte du château face à toute une nuit d'assaut.

                Le Chevalier Rose ne cherche ni titre ni richesse. Il se bat pour ceux qui ne peuvent pas se \
                défendre, et laisse derrière lui des pétales roses là où il est passé. Pour les enfants de \
                Citizen, c'est le plus grand des héros."""));

        // ------------------------------------------------------------ Guts Freaks — Chef des Chasseurs de Dragon
        String loreGuts = """
                Guts Freaks a pris la tête des Chasseurs de Dragon par la force, et c'est par la force qu'il la \
                garde. Impitoyable et ambitieux, il ne sert ni la Couronne ni le peuple de Citizen : il ne sert que \
                lui-même et la réputation de sa bande.

                Pour Guts, un dragon n'est qu'une proie. Ses écailles se vendent, ses os deviennent des trophées, \
                sa mort fait grandir sa légende. Il méprise l'alliance des Dragonniers et considère chaque dragon \
                abattu comme une richesse de plus. Ceux qui le suivent le font par peur, par cupidité, ou par \
                goût du sang — jamais pour protéger le royaume.""";
        l.add(carte("guts_freaks_classique", "guts_freaks", "Guts Freaks", "Chef des Chasseurs de Dragon", "Chasseurs de Dragon",
                Rarete.CLASSIQUE, 30,
                "Chef impitoyable et ambitieux, Guts Freaks dirige les Chasseurs de Dragon. Pour lui, les dragons ne "
                        + "sont que des proies, des trophées et une source de richesse.",
                loreGuts));
        l.add(carte("guts_freaks_rare", "guts_freaks", "Guts Freaks", "Chef des Chasseurs de Dragon", "Chasseurs de Dragon",
                Rarete.RARE, 30,
                "Chef ambitieux et sans scrupule, Guts Freaks mène les Chasseurs de Dragon d'une main de fer, traquant "
                        + "les plus puissantes créatures pour leurs trésors, leurs ressources et la gloire qu'ils apportent.",
                loreGuts));
        l.add(carte("guts_freaks_epique", "guts_freaks", "Guts Freaks", "Chef des Chasseurs de Dragon", "Chasseurs de Dragon",
                Rarete.EPIQUE, 30,
                "Leader impitoyable des Chasseurs de Dragon, Guts Freaks ne traque pas les dragons par devoir, mais "
                        + "pour la gloire, la puissance et les richesses qu'ils offrent.",
                loreGuts));

        // ------------------------------------------------------------ Alistair Veyr — Solitaire des Chasseurs de Dragon
        String loreAlistair = """
                Alistair Veyr porte les couleurs des Chasseurs de Dragon, mais il ne répond à personne, pas même à \
                Guts Freaks. Il chasse seul, disparaît des semaines entières et revient chargé de trophées que les \
                autres n'osent pas réclamer.

                Il n'a aucune loyauté envers la Couronne et ne prétend pas défendre Citizen. Seules comptent sa \
                propre ambition, la gloire de ses chasses et les richesses que lui rapportent les dépouilles des \
                dragons. Même parmi les Chasseurs, on se méfie de lui.""";
        l.add(carte("alistair_veyr_classique", "alistair_veyr", "Alistair Veyr", "Solitaire des Chasseurs de Dragon", "Chasseurs de Dragon",
                Rarete.CLASSIQUE, 40,
                "Chasseur expérimenté et indépendant, Alistair Veyr parcourt les terres à la recherche de dragons, de "
                        + "trophées et de richesses.",
                loreAlistair));
        l.add(carte("alistair_veyr_rare", "alistair_veyr", "Alistair Veyr", "Solitaire des Chasseurs de Dragon", "Chasseurs de Dragon",
                Rarete.RARE, 40,
                "Chasseur indépendant au sein des Chasseurs de Dragon, Alistair Veyr suit sa propre voie, traquant les "
                        + "dragons pour la gloire, les richesses et son ambition personnelle.",
                loreAlistair));
        l.add(carte("alistair_veyr_epique", "alistair_veyr", "Alistair Veyr", "Solitaire des Chasseurs de Dragon", "Chasseurs de Dragon",
                Rarete.EPIQUE, 40,
                "Chasseur sans allégeance, Alistair Veyr parcourt les terres de Citizen pour une seule raison : la "
                        + "traque des dragons. Brutal, cupide et implacable, il ne chasse pas pour le royaume, mais pour la "
                        + "gloire et les richesses qu'offrent leurs dépouilles.",
                loreAlistair));
        return l;
    }

    private static CarteDef carte(String id, String perso, String nom, String titre, String faction, Rarete r, int ordre,
                                  String description, String lore) {
        CarteDef c = new CarteDef();
        c.id = id;
        c.personnage = perso;
        c.nom = nom;
        c.titre = titre;
        c.faction = faction;
        c.rarete = r;
        c.ordre = ordre;
        c.description = description;
        c.lore = lore;
        c.image = id + ".png";
        return c;
    }
}
