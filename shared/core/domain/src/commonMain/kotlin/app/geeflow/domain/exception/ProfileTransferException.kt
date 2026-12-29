package app.geeflow.domain.exception

sealed class ProfileTransferException : IllegalArgumentException()

class NewerProfileVersionException : ProfileTransferException()

class ProfileLimitExceededException : ProfileTransferException()
