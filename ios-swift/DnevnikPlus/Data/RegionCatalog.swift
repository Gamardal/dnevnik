import Foundation

enum RegionCatalog {
    static let systems: [RegionConfig] = [
        RegionConfig(
            id: .myschool,
            name: "ФГИС «Моя школа»",
            shortName: "Моя школа",
            description: "Единая федеральная государственная система для большинства регионов РФ",
            regionsExample: "Воронежская, Калужская, Ростовская, Тюменская обл., Ставрополье и др.",
            portalUrl: "https://myschool.edu.ru",
            gosuslugiAuthUrl: "https://myschool.edu.ru/",
            callbackUrlPatterns: ["myschool.edu.ru/diary", "myschool.edu.ru/home", "token="],
            requiresServerUrl: false,
            defaultServerUrl: "",
            badge: "РФ"
        ),
        RegionConfig(
            id: .dnevnikRu,
            name: "Дневник.ру",
            shortName: "Дневник.ру",
            description: "Региональный электронный дневник с входом через ЕСИА Госуслуги",
            regionsExample: "СПб, Ленобласть, Пермский край, Новосибирская, Омская обл. и др.",
            portalUrl: "https://dnevnik.ru",
            gosuslugiAuthUrl: "https://login.dnevnik.ru/oauth2?response_type=token&client_id=b8006d75-70a9-4291-885c-13d8511bb2ae",
            callbackUrlPatterns: ["access_token=", "dnevnik.ru/userfeed", "schools.dnevnik.ru", "children.dnevnik.ru"],
            requiresServerUrl: false,
            defaultServerUrl: "",
            badge: "Дневник.ру"
        ),
        RegionConfig(
            id: .netschool,
            name: "Сетевой город. Образование",
            shortName: "Сетевой город",
            description: "АИС «Сетевой город» (NetSchool) — укажите адрес портала вашего региона",
            regionsExample: "Челябинская, Самарская, Свердловская обл., Алтайский, Краснодарский край",
            portalUrl: "https://sgo.edu-74.ru",
            gosuslugiAuthUrl: "https://sgo.edu-74.ru/esia/login",
            callbackUrlPatterns: ["/angular/school/", "/asp/Security/", "at="],
            requiresServerUrl: true,
            defaultServerUrl: "https://sgo.edu-74.ru",
            badge: "СГО"
        ),
        RegionConfig(
            id: .bars,
            name: "БАРС.Образование",
            shortName: "БАРС",
            description: "Региональные дневники на базе платформы БАРС.Web-Образование",
            regionsExample: "Татарстан, Башкортостан, Нижегородская, Пензенская, Ярославская обл.",
            portalUrl: "https://edu.tatar.ru",
            gosuslugiAuthUrl: "https://edu.tatar.ru/esia/login",
            callbackUrlPatterns: ["edu.tatar.ru/user", "bars.edu", "/diary"],
            requiresServerUrl: true,
            defaultServerUrl: "https://edu.tatar.ru",
            badge: "БАРС"
        ),
        RegionConfig(
            id: .mesh,
            name: "МЭШ (Москва)",
            shortName: "МЭШ",
            description: "Московская электронная школа — электронный дневник Москвы",
            regionsExample: "Москва",
            portalUrl: "https://school.mos.ru",
            gosuslugiAuthUrl: "https://school.mos.ru/",
            callbackUrlPatterns: ["school.mos.ru/diary", "dnevnik.mos.ru", "access_token="],
            requiresServerUrl: false,
            defaultServerUrl: "",
            badge: "Москва"
        ),
        RegionConfig(
            id: .mosreg,
            name: "Школьный портал (МО)",
            shortName: "МосОбл",
            description: "Электронный дневник Московской области («Моя школа МО»)",
            regionsExample: "Московская область",
            portalUrl: "https://school.mosreg.ru",
            gosuslugiAuthUrl: "https://login.school.mosreg.ru/esialogin/",
            callbackUrlPatterns: ["school.mosreg.ru/userfeed", "school.mosreg.ru/marks"],
            requiresServerUrl: false,
            defaultServerUrl: "",
            badge: "МО"
        ),
    ]
}
