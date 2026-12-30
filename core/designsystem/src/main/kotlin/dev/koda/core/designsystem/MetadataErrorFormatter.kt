package dev.koda.core.designsystem

import android.content.Context
import dev.koda.core.model.MetadataLookupFailure
import dev.koda.core.model.MetadataLookupResult

fun Context.formatMetadataLookupError(
    failure: MetadataLookupResult.Failure,
    notFoundMessage: String
): String {
    return when (failure.reason) {
        MetadataLookupFailure.NO_INTERNET -> getString(R.string.metadata_err_no_internet)
        MetadataLookupFailure.TIMEOUT -> getString(R.string.metadata_err_timeout)
        MetadataLookupFailure.RATE_LIMITED -> getString(R.string.metadata_err_rate_limited)
        MetadataLookupFailure.SERVER_ERROR -> getString(
            R.string.metadata_err_server,
            failure.detail?.takeIf { it.isNotBlank() } ?: "HTTP"
        )
        MetadataLookupFailure.NOT_FOUND -> notFoundMessage
        MetadataLookupFailure.INVALID_QUERY -> getString(R.string.metadata_err_invalid_query)
        MetadataLookupFailure.UNKNOWN -> failure.detail?.takeIf { it.isNotBlank() }
            ?: getString(R.string.metadata_err_unknown)
    }
}
