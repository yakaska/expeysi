package com.expeysi.app.di

import android.content.Context
import com.expeysi.app.data.AccountSession
import com.expeysi.app.data.AuthRepository
import com.expeysi.app.data.ledger.FirestoreCloud
import com.expeysi.app.data.ledger.FirestoreLedgerFamilyGateway
import com.expeysi.app.data.ledger.LedgerDatabaseProvider
import com.expeysi.app.data.ledger.LedgerFamilyGateway
import com.expeysi.app.data.ledger.LedgerSession
import com.expeysi.app.data.ledger.classified
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.tasks.await
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LedgerBindings {
    @Binds
    @Singleton
    abstract fun bindAccountSession(impl: AuthRepository): AccountSession

    @Binds
    @Singleton
    abstract fun bindLedgerFamilyGateway(impl: FirestoreLedgerFamilyGateway): LedgerFamilyGateway
}

@Module
@InstallIn(SingletonComponent::class)
object LedgerModule {
    @Provides
    @Singleton
    fun provideLedgerSession(
        @ApplicationContext context: Context,
        firestore: FirebaseFirestore,
        databases: LedgerDatabaseProvider,
    ): LedgerSession = LedgerSession(
        versionCache = context.getSharedPreferences("ledger-version", Context.MODE_PRIVATE),
        fetchMinimum = {
            try {
                val config = firestore.document("config/app").get(Source.SERVER).await()
                requireNotNull(config.getLong("minVersionCode")) { "minVersionCode is missing" }
            } catch (e: FirebaseFirestoreException) {
                throw e.classified()
            }
        },
        databases = databases,
        cloud = { family -> FirestoreCloud(firestore, family) },
    )
}
