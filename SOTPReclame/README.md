# SOTP RECLAME by misculae

Proiect Android Studio separat, în folderul `SOTPReclame/` din ramura `sotp-reclame` a repository-ului PontajAndroid.

## Construire
- Deschide Android Studio.
- File > Open și selectează folderul `SOTPReclame`.
- Așteaptă sincronizarea Gradle.
- Build > Build APK(s).

## Ce face prototipul
Folosește Android VpnService pentru a intercepta cererile DNS IPv4 către DNS-ul local și blochează o listă mică de domenii publicitare, redirecționând restul către Cloudflare DNS.

## Limitări importante
- Este un prototip inițial, nu o versiune finală verificată pe dispozitiv.
- Filtrarea DNS poate bloca unele reclame și trackere din aplicații și jocuri.
- Nu poate garanta eliminarea reclamelor video din YouTube sau Spotify, deoarece acestea pot fi livrate de aceleași domenii ca și conținutul.
- Nu filtrează încă IPv6, DNS-over-HTTPS/DNS-over-TLS folosit direct de aplicații sau toate formele de reclame.
- Lista de domenii este mică și trebuie extinsă/actualizată.
- Nu activa permanent înainte de testare; dacă o aplicație nu se conectează, oprește VPN-ul din aplicație.

Nu este inclusă nicio funcție de interceptare HTTPS și aplicația nu citește conținutul traficului utilizatorului.
