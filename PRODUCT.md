# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Una persona que usa Mi Mando en su teléfono Android para controlar su propio televisor.

## Product Purpose

Conectar un teléfono a un televisor LG webOS, Android TV o Google TV y usarlo como mando a distancia.

## Positioning

Un mando personal que encuentra televisores compatibles en la red Wi-Fi local, guarda varios televisores con nombres elegidos por la persona y conserva controles de red, teclado, voz, infrarrojo y Wake-on-LAN ya implementados.

## Operating Context

El teléfono y el televisor deben estar conectados a la misma red Wi-Fi para la detección y el control por red.

## Capabilities and Constraints

La aplicación es Android nativa con Jetpack Compose. Debe conservar los protocolos, funciones, navegación y distribución de controles existentes. Los perfiles guardados y sus claves de emparejamiento permanecen locales en el teléfono. El touchpad usa un dedo para puntero y dos dedos para desplazamiento.

## Brand Commitments

El nombre es Mi Mando. La interfaz debe sentirse personal, clara y premium sin imitar la aplicación de referencia.

## Evidence on Hand

Las pantallas y capacidades existentes están implementadas en `app/src/main/java/com/remote/lg/`.

## Product Principles

- La conexión local debe explicarse antes de iniciar un escaneo.
- El mando debe conservar controles familiares y fáciles de localizar.
- La interfaz no debe inventar capacidades ni ocultar el estado de conexión.
- La estética debe diferenciar a Mi Mando sin alterar su funcionamiento.
