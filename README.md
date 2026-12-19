# Test2SComputing_SIMONGeraud

Test technique Java pour la société 2S Computing

- Auteur: Géraud SIMON
- Mail: geraud.simon99@gmail.com
- Date : 16/12/2026

Environnement technique
- Java v21
- JUnit5


## Contexte

Simulation du traitement de données fournies par un radar de poursuite utilisé pour détecter et identifier des satellites et objets en orbite.

Dans le cadre du test technique, le script s'exécute en utilisant un fichier .csv (présent dans /data/) fournissant des données de poursuite sous la forme "horodatage,capteur,valeur,controle". Dans le cadre réel, le script devrait pouvoir être utilisé avec des données fournies en continu sans arrêt imprévu lors d'une donnée incorrecte.


## Exécution du programme

### Prérequis

- Java JDK 21 ou supérieur
- Aucune installation de Maven nécessaire: le projet utilise Maven Wrapper pour gérer la version de Maven et les dépendances.
- Une connexion internet est nécessaire lors de la première utilisation du Wrapper pour télécharger Maven et les dépendances.
- Sur Windows, il est recommandé de cloner le projet dans un répertoire non synchronisé par OneDrive pour éviter un conflit lors de la suppression des fichiers temporaires générés par Maven.


### Configuration

- Les chemins utilisés sont relatifs à la racine du projet.
- Les propriétés du radar sont modifiables dans /config/radar.properties
- Le fichier de données CSV utilisé pour la simulation est stocké dans /data/donnees_poursuite.csv par défaut. Un autre chemin peut être transmis en argument au lancement.
- Les tests unitaires utilisent JUnit 5. Les dépendances sont importées automatiquement avec le projet. 


### Compiler le projet

Depuis la racine du projet, dans un terminal de commande :

- Windows

> .\mvnw.cmd clean package

- Linux/macOS

> .\mvnw clean package


### Lancer le programme

- Windows

> java -cp target/classes main.Main

- Linux/macOS

> java -cp target/classes main.Main

Pour utiliser un autre fichier CSV:

> java -cp target/classes main.Main fichier.csv


### Exécuter les tests

- Windows

> .\mvnw.cmd clean test

- Linux/macOS

> ./mvnw clean test


## Fonctionnement

Le script principal, RadarService.java , fait appel à l'abstraction de la source de données DataReader.java pour recevoir en flux continu les données. Chaque donnée est validée ou rejetée selon plusieurs conditions en utilisant le service DataAnalyzerService.java . 

Une fois une donnée acceptée, elle met à jour l'état du service principal en modifiant les attributs dédiés. L'état de la poursuite est ensuite mis à jour en se basant sur ces attributs, en utilisant une hierarchie dans l'ordre des états.

Dans le cadre du test technique, le programme se stoppe à la fin du fichier .csv .

Pour des tests différents, il est possible de remplacer le fichier .csv ou de modifier le fichier de configuration ( /config/radar.properties) pour changer les paramètres du radar. Il est possible de modifier les seuils de validation et les délais associés aux changements d'état.


## Choix de conception

### Architecture SOLID

- Utilisation d'une abstraction à la source de données : DataReader.java . Ce choix permet de garder l'évolutivité de l'application en remplaçant au besoin la lecture d'un fichier .csv par l'utilisation d'une API avec des données JSON ou d'une base de données, par exemple.

- Responsabilités des services : séparation entre DataAnalyzer.java pour gérer la validation d'un relevé et RadarService.java pour faire évoluer l'état du radar et appliquer les traitements dédiés à la poursuite.

- Injection de dépendances : chaque constructeur de service reçoit de son parent les paramètres et le contexte nécessaires. Cela permet d'éviter des redondances dans les instances et de cloisonner les responsabilités. (Ex: DataAnalyzerService.java n'a pas besoin de connaître DataReader.java , seulement de tester un relevé spécifique avec les éléments de l'état liés à la donnée).


### Architecture Java

- Les modèles de données utilisent des "records" pour simplifier leur déclaration et garantir une structure immuable, les objets comme DataLog n'ayant pas à vocation d'être modifiés.

- Pour gérer l'état de la poursuite, plusieurs appels à RadarService.updateTrackingState() sont réalisés lors de l'itération d'une donnée, car il faut vérifier les délais avant la donnée puis changer l'état avec la nouvelle donnée. Cependant, plusieurs délais terminés peuvent être révélés par la lecture d'une nouvelle donnée. Le tri chronologique puis le traitement itératif de ces délais expirés permet de mettre à jour l'état entre deux traitements, car il faut garder en tête l'ordre hierarchique des états de la poursuite. Pour rappel, c'est l'heure d'expiration d'une échéance qui doit être prise en compte, pas celle de sa source.
=> Un choix de conception à définir serait l'ordre de priorités entre deux délais arrivés à expiration au même timing. Il faudrait donc choisir entre avoir un ordre de priorité défini manuellement ou de se baser sur l'origine des délais. Pour le test, j'ai choisi la première solution pour limiter la complexité du code et alléger la mise en mémoire de données.

- L'utilisation de "switch (SensorName) {...}" a pour objectif d'exploiter un apport de Java 14+ en s'assurant que toutes les valeurs d'une enum soit prises en compte. Si le contexte évolue et que de nouveaux capteurs sont ajoutés au radar, alors le compilateur indiquera une erreur si le switch ne prend pas en compte ces nouvelles valeurs.

- La gestion des erreurs lors de la lecture du fichier ou du parsing remplace la valeur d'un attribut par un null. Cela permet lors du contrôle d'identifier les données à rejeter et de ne pas stopper le programme.


## Tests unitaires

- Utilisation de JUnit 5 

- Validation des règles de lecture et de validation des relevés avec différents paramètres
=> /src/tests/CSVDataReaderTest.java ; /src/tests/DataAnalyzerServiceTest.java 

- Validation du traitement des données, des changements d'état de la poursuite et du déclenchements des délais
=> /src/tests/RadarServiceTest.java

- Suite de tests pour lancer tous les tests en un clic
=> /src/tests/AllTests


## Améliorations possibles

En prenant en compte le cadre hors du test technique et sans contraintes, voici des suggestions d'amélioration :
- La gestion du temps utilise LocalTime et ne teste pas de dates ou de chevauchement entre deux jours. Des données en condition réelles pourraient utiliser une date en plus de l'horodatage. 
=> Utilisation du type LocalDateTime à la place de LocalTime.

- Le chemin du fichier .csv est en dur dans le code. Cela permet de garder l'environnement du test technique restreint et sécurisé.
=> Possibilité de créer une interface pour demander à l'utilisateur de fournir son jeu de données en important un nouveau fichier. Cela demandera l'ajout de contrôles pour vérifier la validité du document et éviter le risque de manipulations externes.

- Le jeu de données utilisé est léger (220 lignes environ). Si on utilise un jeu de données plus lourd ou en continu, des ralentissements ou des problèmes de mémoire pourraient créer des erreurs. 
=> Les relevés acceptés sont stockés sous la forme d'une clé pour optimiser la recherche de doublons. Une autre solution pour alléger la mémoire serait l'archivage dans une base de données ou la suppression des données anciennes après un certain délai.

- Le test utilise un fichier .csv comme source de données. En condition réelle, il serait plus adapté d'avoir une API qui reçoit les données du radar et les exploite. Le programme proposé permet d'évoluer en changeant la source de données (interface DataReader.java) ; cependant, il lit les données sur un modèle "Polling" : le service interroge le lecteur de données afin de récupérer la prochaine donnée.
=> Passer dans un modèle "Event-Driven" où c'est le radar qui transmet l'état de ses capteurs (qui ont des intervalles irrégulières) réduirait les échanges inutiles et activerait le traitement métier du serveur qu'à réception d'une nouvelle donnée. Cela permettrait aussi d'exploiter plusieurs radars qui transmettraient leurs données. Le point particulier à prévoir est la gestion des threads et du buffer, car il ne faut pas perdre des données reçues le temps que les premières soient traitées.

