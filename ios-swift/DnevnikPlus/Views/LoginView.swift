import SwiftUI

struct LoginView: View {
    @EnvironmentObject private var store: DiaryStore
    @State private var selectedRegion: RegionConfig = RegionCatalog.systems[0]
    @State private var serverUrl: String = ""
    @State private var showGosuslugiSheet = false

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                VStack(spacing: 8) {
                    Image(systemName: "book.closed.fill")
                        .font(.system(size: 30))
                        .foregroundStyle(.blue)
                        .frame(width: 58, height: 58)
                        .background(Color.blue.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 16))

                    Text("Дневник+")
                        .font(.largeTitle.bold())

                    Text("Расписание, оценки с важностью, домашние задания и файлы")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(.top, 12)

                VStack(alignment: .leading, spacing: 10) {
                    Text("1. ВЫБЕРИТЕ РЕГИОН И СИСТЕМУ")
                        .font(.caption.bold())
                        .foregroundStyle(.secondary)

                    ForEach(RegionCatalog.systems) { region in
                        let isSelected = region.id == selectedRegion.id
                        Button {
                            selectedRegion = region
                            serverUrl = region.defaultServerUrl.isEmpty ? region.portalUrl : region.defaultServerUrl
                        } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    Text(region.badge)
                                        .font(.caption2.bold())
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(Color.blue.opacity(0.12))
                                        .foregroundStyle(.blue)
                                        .clipShape(RoundedRectangle(cornerRadius: 6))

                                    Text(region.name)
                                        .font(.headline)
                                        .foregroundStyle(.primary)

                                    Spacer()

                                    Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                                        .foregroundStyle(isSelected ? .blue : .secondary)
                                }

                                Text(region.description)
                                    .font(.footnote)
                                    .foregroundStyle(.secondary)
                                    .multilineTextAlignment(.leading)

                                Text("Регионы: \(region.regionsExample)")
                                    .font(.caption2)
                                    .foregroundStyle(.tertiary)
                                    .multilineTextAlignment(.leading)
                            }
                            .padding(14)
                            .background(Color(.secondarySystemGroupedBackground))
                            .overlay(
                                RoundedRectangle(cornerRadius: 16)
                                    .stroke(isSelected ? Color.blue : Color.gray.opacity(0.2), lineWidth: isSelected ? 2 : 1)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 16))
                        }
                        .buttonStyle(.plain)
                    }
                }

                if selectedRegion.requiresServerUrl {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("Адрес портала вашего региона")
                            .font(.footnote.bold())
                        TextField("https://sgo.edu-74.ru", text: $serverUrl)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .keyboardType(.URL)
                            .padding(12)
                            .background(Color(.secondarySystemGroupedBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("2. АВТОРИЗАЦИЯ")
                        .font(.caption.bold())
                        .foregroundStyle(.secondary)

                    Button {
                        showGosuslugiSheet = true
                    } label: {
                        HStack(spacing: 12) {
                            Text("ГУ")
                                .font(.subheadline.bold())
                                .foregroundStyle(.white)
                                .frame(width: 36, height: 36)
                                .background(Color.white.opacity(0.2))
                                .clipShape(RoundedRectangle(cornerRadius: 10))

                            VStack(alignment: .leading, spacing: 2) {
                                Text("Войти через Госуслуги")
                                    .font(.headline)
                                    .foregroundStyle(.white)
                                Text("ЕСИА • \(selectedRegion.shortName)")
                                    .font(.caption)
                                    .foregroundStyle(.white.opacity(0.85))
                            }

                            Spacer()

                            Image(systemName: "arrow.right")
                                .foregroundStyle(.white)
                        }
                        .padding(14)
                        .background(Color(red: 0.05, green: 0.30, blue: 0.83))
                        .clipShape(RoundedRectangle(cornerRadius: 16))
                    }

                    Button {
                        store.loginDemo(region: selectedRegion)
                    } label: {
                        Label("Открыть Демо-режим без входа", systemImage: "sparkles")
                            .font(.subheadline.bold())
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .background(Color(.secondarySystemGroupedBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                    }
                }
            }
            .padding(20)
        }
        .background(Color(.systemGroupedBackground))
        .sheet(isPresented: $showGosuslugiSheet) {
            GosuslugiAuthSheet(
                region: selectedRegion,
                customServerUrl: serverUrl
            ) { session in
                store.login(session: session)
                showGosuslugiSheet = false
            }
        }
    }
}
