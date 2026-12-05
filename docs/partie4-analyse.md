# Partie 4 : tests et analyse des résultats

On teste ici le protocole à jetons de la partie 3.3 (un jeton par fourchette, inspiré de Suzuki-Kasami).

## 1. Les tests

| Type | Classe | Ce qu'on vérifie |
|---|---|---|
| Unitaire | `TokenNodeTest` | Demandes horodatées (horloge de Lamport), le jeton va à la demande la plus ancienne (à égalité, au plus petit id), doublons ignorés, fourchettes prises dans l'ordre croissant, renvoi des demandes, interruption, entrées invalides |
| Unitaire | `HttpPeerTransportTest` | La demande part vers tous les autres mais pas vers soi ; le jeton est renvoyé tant que le destinataire ne répond pas 2xx ; après `close()`, l'envoi est abandonné sans erreur |
| Unitaire | `TokenControllerTest`, `TokenPropertiesTest` | Codes HTTP 202 / 200 / 400 ; validation de la configuration |
| Intégration | `TokenProfileTest` | Avec le profil `token`, Spring utilise bien `TokenNode` |
| Intégration | `TokenHttpIntegrationTest` | 3 vrais philosophes Spring qui se parlent en HTTP ; chacun mange au moins 10 fois, jamais deux sur la même fourchette |
| Concurrence | `TokenProtocolConcurrencyTest` | 5 philosophes qui ont faim en permanence, 30 repas chacun, sur un faux réseau en mémoire : jamais deux sur la même fourchette, tout le monde finit, et personne n'est loin derrière les autres |
| Résilience | `TokenProtocolConcurrencyTest`, `HttpPeerTransportTest` | 30 % de demandes perdues, jetons reçus en double, messages retardés et dans le désordre (0 à 5 ms), philosophe indisponible puis de retour (503 puis 200), philosophe en panne pour de bon |

Dans le test d'intégration, on vérifie l'exclusion entre `acquire()` et `release()`, avec un décorateur de `ForkStrategy`. On ne peut pas le faire avec les événements `EATING` / `DONE`, parce que `DONE` est envoyé après `release()` : un voisin peut donc commencer à manger avant qu'on reçoive ce `DONE`.

## 2. Résultats

Sûreté : on n'a jamais vu deux philosophes utiliser la même fourchette, même avec des pertes, des doublons et des délais.

Interblocage : dans tous les scénarios sans panne définitive, tous les philosophes finissent leurs repas.

Équité : au départ, notre test vérifiait qu'au moment où le premier philosophe a fini ses 30 repas, les autres en avaient fait au moins la moitié. Il échouait à chaque fois. On a donc affiché les repas de chacun sur 15 exécutions (5 philosophes en anneau, tous affamés en permanence) :

| P0 | P1 | P2 | P3 | P4 |
|---|---|---|---|---|
| 8-14 | 11-20 | 13-21 | 30 | 8-14 |

P3 finit toujours premier, et P0 et P4 mangent environ 3 fois moins. Ça vient de la prise des fourchettes dans l'ordre croissant : P0 (0,1) et P4 (0,4) doivent tous les deux prendre F0 en premier, et P0 garde F0 pendant qu'il attend F1. De son côté, P3 (3,4) récupère F4 presque tout de suite, parce que P4 la cède tant qu'il n'a pas F0. La file triée par (Lamport, id) rend chaque fourchette équitable, mais ça ne suffit pas pour que les philosophes mangent autant les uns que les autres.

Comme personne n'est bloqué, on a gardé le protocole et changé le test : il vérifie maintenant que personne n'est en dessous de 1/6 des repas du premier. Pour corriger ça, il faudrait revoir la priorité entre les deux fourchettes dans la partie 3.3.

Panne définitive : si P3 s'arrête pour de bon, le jeton F3 est perdu avec lui. P2, qui a besoin de F3, ne mange plus, alors que P0 et P1 continuent. Notre protocole ne sait pas recréer un jeton perdu. Avec ZooKeeper (partie 3.4), ce cas est géré : le nœud éphémère d'un client mort est supprimé quand sa session expire.

## 3. Ce que les tests prouvent, et ce qu'ils ne prouvent pas

Les tests montrent ces propriétés, mais seulement sur les exécutions qu'on a lancées :
- deux philosophes n'utilisent jamais la même fourchette en même temps ;
- pas d'interblocage ni de famine dans les scénarios testés ;
- le protocole supporte les demandes perdues, les jetons en double, les délais et les indisponibilités courtes ;
- la file d'un jeton respecte l'ordre (horodatage, id) (tests unitaires, qui eux sont déterministes).

Pour en être sûr dans tous les cas, il faudrait une vérification formelle, par exemple un modèle TLA+ vérifié avec TLC pour N = 3. Ça permettrait de vérifier :
- l'exclusion mutuelle et l'unicité de chaque jeton pour tous les ordres possibles des messages, des doublons et des délais ;
- que tout philosophe qui a faim finit par manger. C'est une propriété sur des exécutions infinies : un test, qui s'arrête forcément, ne peut pas la prouver ;
- une borne sur le temps d'attente d'un philosophe.

## 4. Limites

- Les tests de concurrence ne voient que quelques ordonnancements à chaque exécution (on les répète avec `@RepeatedTest`). Qu'ils passent ne prouve pas qu'il n'y a pas de bug.
- `InMemoryNetwork` simule des pertes, des doublons et des délais, mais pas des messages corrompus ni une coupure réseau qui dure.
- On ne teste pas le cas où un philosophe s'arrête pendant qu'il tient un jeton, ou pendant qu'un jeton est en route vers lui. Le jeton est alors perdu (voir plus haut).
- Au plus 5 philosophes en mémoire et 3 en HTTP.
- Les temps de réflexion et de repas sont réduits à quelques millisecondes pour que les tests soient rapides. C'est le pire cas pour la contention, pas un usage normal.
