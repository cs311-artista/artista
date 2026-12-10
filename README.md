# Artista

Artista is an Android application designed for both regular and occasional art lovers who want to discover artworks and exhibitions that match their interests, especially when exploring a new city.

New contributors should start with the [Contribution](https://github.com/cs311-artista/artista/wiki/Contribution) wiki page, which outlines how the repository is organized and how to contribute.

---

## Overview & Pitch

Artista is designed for both regular and occasional art lovers who are visiting
a new city and do not know where to find artworks that match their interests.
Today, discovering whether a specific artist is represented in a city often requires searching through multiple museum websites.

For example, Emma, a 23-year-old art enthusiast visiting a new city, may
want to know whether any works from her favorite artist are currently displayed
nearby, but finding this information can be time-consuming and fragmented.

Artista solves this problem by helping users locate artworks geographically
and discover where they can see them, whether in a museum or gallery. Users can search for specific artists or artworks, access information such as creation history, year, and materials used, and turn on notifications for individual artworks so they are alerted when they are near one. Users can also add their friends with a friend code and visit their pages to see their favourite artists and saved artworks.

---

## Architecture & Split-App Model

The Wikidata Action API will be used for retrieving individual entities and their properties, such as artwork titles, artists and locations. The Wikidata SPARQL endpoint will complement the Action API by allowing more complex queries, such as discovering artworks by a particular artist, finding artworks located in a specific museum or filtering artworks according to multiple criteria.

In terms of the architectural structure of the app itself, it follows the [MVVM design](https://github.com/cs311-artista/artista/wiki/Application-Architectural-Design#design-philosophy) philosophy. The diagram bellow shows the currently intended design, as well as the interactions between modules. This diagram is representative of the *current* state and currently *intended* future state of the application. It is not final. **It may change**, for example when new screens and features get added by the team. For more detailed information, [click here](https://github.com/cs311-artista/artista/wiki/Application-Architectural-Design#Current-Architecture).

![Architecture diagram](resources/architecture_v3.png)

---

## Multi-User Support & Community

Users sign in with Google through Firebase Authentication. Their account keeps
their saved artworks and favourite artists. For each saved artwork, they can
turn on a notification that alerts them when they are close to it. They can add
friends using a friend code and open a friend's page to see that friend's
favourite artists and saved artworks.

---

## Sensor Integration: GPS

GPS is a core part of Artista because the app is designed around the geographical discovery of art. The user’s location is used to identify and prioritize nearby artworks, museums and galleries so the content displayed by the app changes depending on where the user is.

>[!WARNING]
>In order to work on this project, make sure to include the fields `MAPS_API_KEY=???` and `ORS_API_KEY=???` inside the _local.properties_ file of your project. **This file must _not_ be added to git.**
>
>- `MAPS_API_KEY`: Used for Google Maps integration. The key can be retrieved by Artista team-members [here](https://console.cloud.google.com/apis/credentials?project=artista-b15e3).
>- `ORS_API_KEY`: Used to compute walking routes to artworks with the OpenRouteService API. Artista team-members should use the API key shared with them privately.
---

## Offline Mode

In offline mode, users can still access the artworks they have previously saved including their main details such as the artist, title, year, and
description. Without an internet connection, users cannot search for new artworks, but actions performed offline,
such as saving an already available artwork or changing their username, are synchronized with Firebase once the
connection is restored.

---

## App Mockup

The app mockup is designed on [Figma](https://www.figma.com/design/KqbZRf6ksgbnecninyG9DO/Artista-Dev?node-id=846-852).

---

## Team Members

- Alex Estella ([@IJJA3141](https://github.com/IJJA3141))
- Felix Burchardt ([@5kyPhy](https://github.com/5kyPhy))
- Kaio Rodrigo Freitas Pereira Nascimento ([@krfpn](https://github.com/krfpn))
- Maksim Romanov ([@hixeum](https://github.com/hixeum))
- Patrick McDaniel ([@patrickmcdan](https://github.com/patrickmcdan))
- Timothee Guitard ([@Timz3rr](https://github.com/Timz3rr))
- Timothy Byron-Exarcos ([@timo-by](https://github.com/timo-by))

---

## Coaches

- Alexis Poudens ([@AlexisPDS](https://github.com/AlexisPDS))
- Rania Hida ([@Rania5724](https://github.com/Rania5724))
