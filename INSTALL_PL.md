# SlayTube: instalacja krok po kroku

SlayTube to darmowa aplikacja na Androida do pobierania filmów i muzyki z YouTube. Bez reklam, bez kont i bez zbierania danych.

## Wymagania

- Android 10 lub nowszy
- około 300 MB wolnego miejsca (sama aplikacja ma ok. 100 MB, bo cały silnik działa na telefonie)

## Instalacja

1. Wejdź na stronę z najnowszą wersją:
   **https://github.com/slayter025/SlayTube/releases/latest**
2. W sekcji **Assets** pobierz plik:
   - **`app-arm64-v8a-release.apk`**: dla prawie każdego telefonu z ostatnich lat. **Jeśli nie wiesz, który wybrać, bierz ten.**
   - `app-armeabi-v7a-release.apk`: tylko dla bardzo starych telefonów
   - `app-x86_64-release.apk`: dla emulatorów i Chromebooków
3. Otwórz pobrany plik (z powiadomienia albo z folderu **Pobrane**).
4. Android zapyta o zgodę na instalowanie aplikacji z przeglądarki lub menedżera plików. Dotknij **Ustawienia**, włącz **Zezwalaj z tego źródła** i wróć.
5. Dotknij **Zainstaluj**.

### Ostrzeżenie Play Protect

Jeśli pojawi się komunikat Google Play Protect („Nieznana aplikacja” lub „Zablokowano instalację”), dotknij **Więcej szczegółów → Zainstaluj mimo to**. To ostrzeżenie pojawia się przy każdej aplikacji instalowanej spoza Sklepu Play. SlayTube nie może być w Sklepie Play, bo Google nie dopuszcza tam aplikacji do pobierania z YouTube.

## Pierwsze uruchomienie

- Zezwól na **powiadomienia**: dzięki nim widzisz postęp pobierania i dostajesz informację o zakończeniu.
- Pierwszy start trwa kilka sekund dłużej, bo aplikacja przygotowuje silnik.
- Pliki zapisują się w folderach **Movies/SlayTube**, **Music/SlayTube** i **Pictures/SlayTube**.

## Aktualizacje

Nie musisz już wchodzić na GitHuba. Gdy pojawi się nowa wersja, SlayTube sam ją pokaże i zainstaluje po dotknięciu **Aktualizuj teraz**. Możesz też sprawdzić ręcznie: **Ustawienia → Sprawdź aktualizacje aplikacji**.

Za pierwszym razem Android poprosi o zgodę na instalowanie aplikacji z SlayTube: włącz ją, wróć i dotknij **Zainstaluj**.

## Coś nie działa?

- Przy nieudanym pobraniu dotknij ikony **robaczka** na karcie błędu.
- Albo: **Ustawienia → Zgłoś problem**.

Zgłoszenie ma już wszystkie potrzebne informacje techniczne, wystarczy wysłać je mailem. Możesz też napisać na Discordzie.

### Najczęstsze problemy

- **„Wybrany format nie jest dostępny”**: wybierz niższą jakość albo zaktualizuj silnik w **Ustawienia → Aktualizuj silnik**. YouTube często coś zmienia, a aktualizacja silnika zwykle to naprawia.
- **Pobieranie w nocy nie startuje**: w **Ustawienia → Optymalizacja baterii** pozwól SlayTube działać w tle. Na telefonach Xiaomi, Samsung i Huawei warto też w ustawieniach baterii telefonu ustawić dla SlayTube tryb „Bez ograniczeń”.

## Wsparcie

SlayTube jest darmowy i taki zostanie. Jeśli Ci się podoba, możesz postawić mi kawę: **https://buycoffee.to/slayter** ☕

Dzięki i udanych pobrań!
**Slayter**
